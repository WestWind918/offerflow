package com.offerflow.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("notification_message")
public class NotificationMessage {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    /** 粘贴的校招群通知原文 */
    private String rawText;
    /** 规则解析结果 JSON：公司/岗位/时间/链接/截止 */
    private String parsedResult;
    private LocalDateTime scheduleTime;
    /** 0未处理 1已生成日程/投递 */
    private Integer processed;
    private LocalDateTime createdAt;
}
