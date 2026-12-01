package com.offerflow.dto;

import lombok.Data;

/** 校招通知的规则解析结果（字段解析不出即为 null，由用户补填） */
@Data
public class ParsedNotification {
    private String company;
    private String position;
    /** 行动时间（宣讲/笔试/面试），ISO 字符串 */
    private String eventTime;
    /** 投递/报名截止时间，ISO 字符串 */
    private String deadline;
    private String url;
}
