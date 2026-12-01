package com.offerflow.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AuthRequest {

    @NotBlank(message = "用户名不能为空")
    @Size(min = 3, max = 32, message = "长度 3-32")
    private String username;

    @NotBlank(message = "密码不能为空")
    @Size(min = 6, max = 64, message = "长度 6-64")
    private String password;

    private String nickname;
    /** 接收提醒/周报的邮箱 */
    private String email;
}
