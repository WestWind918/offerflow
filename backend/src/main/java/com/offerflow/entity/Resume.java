package com.offerflow.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("resume")
public class Resume {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    /** 母版名称，如：后端通用版 */
    private String title;
    /** 简历正文（Markdown） */
    private String content;
    private String filePath;
    /** 是否当前主投版本 */
    private Integer isCurrent;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
