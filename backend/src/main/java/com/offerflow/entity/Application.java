package com.offerflow.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("application")
public class Application {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Long positionId;
    /** ApplicationStatus 枚举名 */
    private String status;
    /** 下次行动截止时间，提醒任务扫描此列 */
    private LocalDateTime nextActionDeadline;
    /** 提醒幂等标记：0未发 1已发 */
    private Integer remindSent;
    /** 投递凭证 JSON，各字段值 AES-GCM 加密后存储 */
    private String credentials;
    /** 乐观锁：并发流转时防止状态互相覆盖 */
    @Version
    private Integer version;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
