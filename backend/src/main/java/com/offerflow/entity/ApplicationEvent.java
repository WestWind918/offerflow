package com.offerflow.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("application_event")
public class ApplicationEvent {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long applicationId;
    private String fromStatus;
    private String toStatus;
    private Long userId;
    private String remark;
    private LocalDateTime createdAt;
}
