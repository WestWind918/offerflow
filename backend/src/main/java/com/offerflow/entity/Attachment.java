package com.offerflow.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("attachment")
public class Attachment {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long positionId;
    private Long userId;
    /** 原始文件名 */
    private String fileName;
    /** 磁盘相对路径 uploads/{userId}/{uuid}.ext */
    private String storedPath;
    private String mime;
    private Long size;
    /** PDF/DOCX 正文抽取结果，扫描件/失败为 null */
    private String extractedText;
    private LocalDateTime createdAt;
}
