package com.offerflow.controller;

import com.offerflow.common.Result;
import com.offerflow.dto.NotificationConfirmRequest;
import com.offerflow.entity.NotificationMessage;
import com.offerflow.security.UserContext;
import com.offerflow.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;

    /** 粘贴通知原文，返回规则解析结果（解析不出的字段为 null，前端补填） */
    @PostMapping("/parse")
    public Result<Map<String, Object>> parse(@RequestBody Map<String, String> body) {
        NotificationMessage msg = notificationService.parse(UserContext.currentUserId(), body.get("rawText"));
        return Result.ok(Map.of("id", msg.getId(), "parsed", msg.getParsedResult()));
    }

    @GetMapping
    public Result<List<NotificationMessage>> list(@RequestParam(defaultValue = "20") int limit) {
        return Result.ok(notificationService.list(UserContext.currentUserId(), limit));
    }

    /** 确认解析结果 → 自动建公司/岗位（不存在时）→ 生成投递 */
    @PostMapping("/{id}/confirm")
    public Result<Long> confirm(@PathVariable Long id, @RequestBody NotificationConfirmRequest req) {
        return Result.ok(notificationService.confirm(UserContext.currentUserId(), id, req));
    }
}
