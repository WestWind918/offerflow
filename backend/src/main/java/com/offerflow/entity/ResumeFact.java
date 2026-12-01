package com.offerflow.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 经历事实库条目。LLM 定制简历时只允许引用本表内容，作为防幻觉的事实边界。
 */
@Data
@TableName("resume_fact")
public class ResumeFact {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    /** project/internship/skill/award/education */
    private String category;
    private String title;
    /** 事实描述原文，禁止虚构 */
    private String content;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
