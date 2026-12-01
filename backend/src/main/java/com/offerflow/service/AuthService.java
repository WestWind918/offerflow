package com.offerflow.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.offerflow.common.BusinessException;
import com.offerflow.dto.AuthRequest;
import com.offerflow.entity.User;
import com.offerflow.mapper.UserMapper;
import com.offerflow.security.JwtUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;

    public Map<String, Object> register(AuthRequest req) {
        Long exists = userMapper.selectCount(
                Wrappers.<User>lambdaQuery().eq(User::getUsername, req.getUsername()));
        if (exists > 0) {
            throw new BusinessException(409, "用户名已存在");
        }
        User user = new User();
        user.setUsername(req.getUsername());
        user.setPassword(passwordEncoder.encode(req.getPassword()));
        user.setNickname(req.getNickname());
        user.setEmail(req.getEmail());
        userMapper.insert(user);
        return tokenResponse(user);
    }

    public Map<String, Object> login(AuthRequest req) {
        User user = userMapper.selectOne(
                Wrappers.<User>lambdaQuery().eq(User::getUsername, req.getUsername()));
        // 统一错误信息，避免暴露用户名是否存在
        if (user == null || !passwordEncoder.matches(req.getPassword(), user.getPassword())) {
            throw new BusinessException(401, "用户名或密码错误");
        }
        return tokenResponse(user);
    }

    private Map<String, Object> tokenResponse(User user) {
        String token = jwtUtil.generate(user.getId(), user.getUsername());
        return Map.of("token", token, "userId", user.getId(), "nickname",
                user.getNickname() == null ? user.getUsername() : user.getNickname());
    }
}
