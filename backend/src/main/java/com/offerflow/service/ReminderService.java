package com.offerflow.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.offerflow.entity.Application;
import com.offerflow.mapper.ApplicationMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 截止提醒扫描：单机 Spring Scheduler + Redis SETNX 锁 + DB 幂等标记，三层防重。
 * <p>
 * 1) SETNX 扫描锁：即使误配多实例/线程重入，同一时刻只有一个扫描在跑；
 * 2) remind_sent 条件更新（UPDATE ... WHERE remind_sent=0）：影响行数为 0 即已被处理，天然幂等；
 * 3) 新 deadline 写入时 remind_sent 会重置为 0（见 ApplicationService.transition），提醒可再发。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReminderService {

    private static final String SCAN_LOCK_KEY = "offerflow:lock:reminder-scan";

    private final ApplicationMapper applicationMapper;
    private final StringRedisTemplate redis;

    /** 提前 N 小时内到期（含已逾期）的未提醒记录都要提醒 */
    @Value("${app.reminder.window-hours:24}")
    private int windowHours;

    @Scheduled(fixedDelayString = "${app.reminder.scan-interval-ms:60000}")
    public void scan() {
        // SETNX + TTL：拿到锁才扫描；TTL 兜底进程崩溃后锁不释放
        Boolean locked = redis.opsForValue()
                .setIfAbsent(SCAN_LOCK_KEY, "1", Duration.ofSeconds(55));
        if (!Boolean.TRUE.equals(locked)) {
            return;
        }
        try {
            doScan();
        } catch (Exception e) {
            log.error("截止提醒扫描失败", e);
        } finally {
            redis.delete(SCAN_LOCK_KEY);
        }
    }

    private void doScan() {
        LocalDateTime until = LocalDateTime.now().plusHours(windowHours);
        List<Application> due = applicationMapper.selectList(
                Wrappers.<Application>lambdaQuery()
                        .eq(Application::getRemindSent, 0)
                        .isNotNull(Application::getNextActionDeadline)
                        .le(Application::getNextActionDeadline, until)
                        .ne(Application::getStatus, "REJECTED"));
        for (Application app : due) {
            // 条件更新即幂等闸门：只有 0→1 的那一次会成功
            int rows = applicationMapper.update(null,
                    Wrappers.<Application>lambdaUpdate()
                            .set(Application::getRemindSent, 1)
                            .eq(Application::getId, app.getId())
                            .eq(Application::getRemindSent, 0));
            if (rows > 0) {
                notify(app);
            }
        }
    }

    /**
     * W3 先落日志；W4 接邮件/站内通知渠道时替换此方法实现即可。
     */
    private void notify(Application app) {
        log.info("[截止提醒] 投递#{} 状态={} 截止时间={} 请尽快处理",
                app.getId(), app.getStatus(), app.getNextActionDeadline());
    }
}
