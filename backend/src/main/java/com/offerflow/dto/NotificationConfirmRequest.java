package com.offerflow.dto;

import lombok.Data;

import java.time.LocalDateTime;

/** 通知确认生成投递的请求：公司名不存在会自动建 */
@Data
public class NotificationConfirmRequest {
    private String companyName;
    private String positionTitle;
    private LocalDateTime deadline;
    /** true 时把通知原文存档为该岗位的 jd_text（已有则不覆盖），供匹配分析/定制简历使用 */
    private Boolean archiveJd;
}
