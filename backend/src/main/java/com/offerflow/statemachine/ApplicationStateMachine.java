package com.offerflow.statemachine;

import com.offerflow.common.BusinessException;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * 投递状态机：转移表校验非法流转。
 * 刻意不引入 Spring Statemachine——单机单表场景下转移表 + 事件表足够，
 * 这也是面试"为什么不用现成框架"的答案。
 */
@Component
public class ApplicationStateMachine {

    /** 12 种合法流转。INTERVIEW→INTERVIEW 表示进入下一轮面试。 */
    private static final Map<ApplicationStatus, Set<ApplicationStatus>> TRANSITIONS =
            new EnumMap<>(ApplicationStatus.class);

    static {
        TRANSITIONS.put(ApplicationStatus.SAVED,
                EnumSet.of(ApplicationStatus.APPLIED, ApplicationStatus.REJECTED));
        TRANSITIONS.put(ApplicationStatus.APPLIED,
                EnumSet.of(ApplicationStatus.WRITTEN_TEST, ApplicationStatus.INTERVIEW,
                        ApplicationStatus.REJECTED));
        TRANSITIONS.put(ApplicationStatus.WRITTEN_TEST,
                EnumSet.of(ApplicationStatus.INTERVIEW, ApplicationStatus.REJECTED));
        TRANSITIONS.put(ApplicationStatus.INTERVIEW,
                EnumSet.of(ApplicationStatus.INTERVIEW, ApplicationStatus.OFFER,
                        ApplicationStatus.REJECTED));
        // OFFER 后仍可标记为拒绝（拒 offer）
        TRANSITIONS.put(ApplicationStatus.OFFER,
                EnumSet.of(ApplicationStatus.REJECTED));
        // 挂了之后允许重新投递
        TRANSITIONS.put(ApplicationStatus.REJECTED,
                EnumSet.of(ApplicationStatus.APPLIED));
    }

    public boolean canTransit(ApplicationStatus from, ApplicationStatus to) {
        return TRANSITIONS.getOrDefault(from, EnumSet.noneOf(ApplicationStatus.class)).contains(to);
    }

    public void validate(ApplicationStatus from, ApplicationStatus to) {
        if (!canTransit(from, to)) {
            throw new BusinessException(400,
                    String.format("非法状态流转：%s(%s) → %s(%s)",
                            from.name(), from.getLabel(), to.name(), to.getLabel()));
        }
    }

    /** 供前端渲染"可流转按钮" */
    public Set<ApplicationStatus> allowedNext(ApplicationStatus from) {
        return TRANSITIONS.getOrDefault(from, EnumSet.noneOf(ApplicationStatus.class));
    }
}
