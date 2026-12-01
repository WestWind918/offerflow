package com.offerflow.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * LLM 定制简历版本，与投递记录双向关联：可回答"这家发的哪版"。
 */
@Data
@TableName("resume_version")
public class ResumeVersion {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long resumeId;
    private Long applicationId;
    /** 生成时的 JD 原文快照 */
    private String jdSnapshot;
    private String model;
    private String promptVersion;
    /** 与母版的差异摘要 */
    private String diffSummary;
    private String content;
    private LocalDateTime createdAt;
}
