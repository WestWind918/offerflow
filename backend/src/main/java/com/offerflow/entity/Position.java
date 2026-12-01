package com.offerflow.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("position")
public class Position {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long companyId;
    private String title;
    private String jdUrl;
    /** JD 原文（粘贴/附件抽取），LLM 建档与匹配分析的输入 */
    private String jdText;
    /** 标签，逗号分隔：后端/算法/内推等 */
    private String tags;
    private String note;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
