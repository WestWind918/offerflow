package com.offerflow.security;

import com.offerflow.common.BusinessException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 当前登录用户工具。principal 即 JwtAuthFilter 放入的 userId。
 */
public final class UserContext {

    private UserContext() {
    }

    public static Long currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Long userId) {
            return userId;
        }
        throw new BusinessException(401, "未登录");
    }
}
