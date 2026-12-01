package com.offerflow.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("user")
public class User {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String username;
    /** BCrypt 密文，接口层禁止原样返回 */
    private String password;
    private String nickname;
    /** 接收提醒/周报的邮箱 */
    private String email;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
