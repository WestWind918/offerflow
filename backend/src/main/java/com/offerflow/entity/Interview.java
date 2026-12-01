package com.offerflow.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("interview")
public class Interview {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long applicationId;
    /** 第几轮 */
    private Integer roundNo;
    /** 电话/技术/HR/加试 */
    private String type;
    private LocalDateTime interviewTime;
    /** 通过/挂/待定 */
    private String result;
    /** 面经复盘 */
    private String note;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
