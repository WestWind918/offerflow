package com.offerflow.dto;

import com.offerflow.statemachine.ApplicationStatus;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class TransitionRequest {

    @NotNull(message = "目标状态不能为空")
    private ApplicationStatus toStatus;

    /** 流转备注，如"三面挂，算法弱"，进事件表 */
    private String remark;

    /** 可同步更新下次行动截止时间，如笔试链接的 deadline */
    private LocalDateTime nextActionDeadline;
}
