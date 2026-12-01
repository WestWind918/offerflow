package com.offerflow.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.offerflow.common.BusinessException;
import com.offerflow.dto.TransitionRequest;
import com.offerflow.entity.Application;
import com.offerflow.entity.ApplicationEvent;
import com.offerflow.mapper.ApplicationEventMapper;
import com.offerflow.mapper.ApplicationMapper;
import com.offerflow.statemachine.ApplicationStatus;
import com.offerflow.statemachine.ApplicationStateMachine;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ApplicationService {

    private final ApplicationMapper applicationMapper;
    private final ApplicationEventMapper eventMapper;
    private final ApplicationStateMachine stateMachine;
    private final ObjectMapper objectMapper;

    /** 新建投递，初始状态 SAVED */
    public Long create(Long userId, Long positionId) {
        Application app = new Application();
        app.setUserId(userId);
        app.setPositionId(positionId);
        app.setStatus(ApplicationStatus.SAVED.name());
        app.setRemindSent(0);
        app.setVersion(0);
        applicationMapper.insert(app);
        return app.getId();
    }

    /**
     * 状态流转：转移表校验 → 乐观锁更新 → 写事件表，同一事务。
     * updateById 影响行数为 0 说明 version 冲突（并发覆盖），直接拒绝。
     */
    @Transactional(rollbackFor = Exception.class)
    public void transition(Long userId, Long applicationId, TransitionRequest req) {
        Application app = applicationMapper.selectById(applicationId);
        if (app == null || !app.getUserId().equals(userId)) {
            throw new BusinessException(404, "投递记录不存在");
        }
        ApplicationStatus from = ApplicationStatus.valueOf(app.getStatus());
        stateMachine.validate(from, req.getToStatus());

        app.setStatus(req.getToStatus().name());
        if (req.getNextActionDeadline() != null) {
            app.setNextActionDeadline(req.getNextActionDeadline());
            app.setRemindSent(0); // 新 deadline 需要重新提醒
        }
        int rows = applicationMapper.updateById(app);
        if (rows == 0) {
            throw new BusinessException(409, "该记录已被并发修改，请刷新后重试");
        }

        ApplicationEvent event = new ApplicationEvent();
        event.setApplicationId(applicationId);
        event.setFromStatus(from.name());
        event.setToStatus(req.getToStatus().name());
        event.setUserId(userId);
        event.setRemark(req.getRemark());
        eventMapper.insert(event);
    }

    /** 分页只返回当前用户自己的投递 */
    public IPage<Application> page(Long userId, long pageNo, long pageSize, String status) {
        return applicationMapper.selectPage(new Page<>(pageNo, pageSize),
                Wrappers.<Application>lambdaQuery()
                        .eq(Application::getUserId, userId)
                        .eq(status != null && !status.isBlank(), Application::getStatus, status)
                        .orderByDesc(Application::getUpdatedAt));
    }

    /** 时间线：校验归属后按时间正序返回全部流转事件 */
    public List<ApplicationEvent> timeline(Long userId, Long applicationId) {
        requireOwned(userId, applicationId);
        return eventMapper.selectList(
                Wrappers.<ApplicationEvent>lambdaQuery()
                        .eq(ApplicationEvent::getApplicationId, applicationId)
                        .orderByAsc(ApplicationEvent::getCreatedAt));
    }

    /** 读取投递凭证（键值对，明文存储） */
    @SuppressWarnings("unchecked")
    public Map<String, String> getCredentials(Long userId, Long applicationId) {
        Application app = requireOwned(userId, applicationId);
        if (app.getCredentials() == null || app.getCredentials().isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(app.getCredentials(), Map.class);
        } catch (Exception e) {
            throw new BusinessException(500, "凭证数据损坏");
        }
    }

    /** 保存投递凭证：整包覆盖，空值字段自动剔除 */
    public void saveCredentials(Long userId, Long applicationId, Map<String, String> credentials) {
        Application app = requireOwned(userId, applicationId);
        Map<String, String> cleaned = credentials.entrySet().stream()
                .filter(e -> e.getKey() != null && !e.getKey().isBlank()
                        && e.getValue() != null && !e.getValue().isBlank())
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue,
                        (a, b) -> b, LinkedHashMap::new));
        try {
            app.setCredentials(cleaned.isEmpty() ? null : objectMapper.writeValueAsString(cleaned));
        } catch (Exception e) {
            throw new BusinessException(500, "凭证序列化失败");
        }
        applicationMapper.updateById(app);
    }

    /** 直接设置下次行动截止时间（通知确认场景），新 deadline 需重置提醒标记 */
    public void updateDeadline(Long applicationId, java.time.LocalDateTime deadline) {
        applicationMapper.update(null,
                Wrappers.<Application>lambdaUpdate()
                        .set(Application::getNextActionDeadline, deadline)
                        .set(Application::getRemindSent, 0)
                        .eq(Application::getId, applicationId));
    }

    private Application requireOwned(Long userId, Long applicationId) {
        Application app = applicationMapper.selectById(applicationId);
        if (app == null || !app.getUserId().equals(userId)) {
            throw new BusinessException(404, "投递记录不存在");
        }
        return app;
    }
}
