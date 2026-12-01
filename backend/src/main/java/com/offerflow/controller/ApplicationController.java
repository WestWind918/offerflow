package com.offerflow.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.offerflow.common.Result;
import com.offerflow.dto.TransitionRequest;
import com.offerflow.entity.Application;
import com.offerflow.entity.ApplicationEvent;
import com.offerflow.security.UserContext;
import com.offerflow.service.ApplicationService;
import com.offerflow.statemachine.ApplicationStatus;
import com.offerflow.statemachine.ApplicationStateMachine;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/applications")
@RequiredArgsConstructor
public class ApplicationController {

    private final ApplicationService applicationService;
    private final ApplicationStateMachine stateMachine;

    @GetMapping
    public Result<IPage<Application>> page(@RequestParam(defaultValue = "1") long pageNo,
                                           @RequestParam(defaultValue = "20") long pageSize,
                                           @RequestParam(required = false) String status) {
        return Result.ok(applicationService.page(UserContext.currentUserId(), pageNo, pageSize, status));
    }

    @PostMapping
    public Result<Long> create(@RequestParam Long positionId) {
        return Result.ok(applicationService.create(UserContext.currentUserId(), positionId));
    }

    /** 状态流转，非法流转返回 400，并发冲突返回 409 */
    @PutMapping("/{id}/transition")
    public Result<Void> transition(@PathVariable Long id,
                                   @Valid @RequestBody TransitionRequest req) {
        applicationService.transition(UserContext.currentUserId(), id, req);
        return Result.ok();
    }

    @GetMapping("/{id}/timeline")
    public Result<List<ApplicationEvent>> timeline(@PathVariable Long id) {
        return Result.ok(applicationService.timeline(UserContext.currentUserId(), id));
    }

    /** 投递凭证（网申账号/邮箱/内推码等键值对） */
    @GetMapping("/{id}/credentials")
    public Result<Map<String, String>> getCredentials(@PathVariable Long id) {
        return Result.ok(applicationService.getCredentials(UserContext.currentUserId(), id));
    }

    @PutMapping("/{id}/credentials")
    public Result<Void> saveCredentials(@PathVariable Long id,
                                        @RequestBody Map<String, String> credentials) {
        applicationService.saveCredentials(UserContext.currentUserId(), id, credentials);
        return Result.ok();
    }

    /** 状态枚举 + 转移表，供前端渲染看板列与可流转按钮 */
    @GetMapping("/statuses")
    public Result<Map<String, Object>> statuses() {
        List<Map<String, Object>> list = Arrays.stream(ApplicationStatus.values())
                .map(s -> Map.<String, Object>of(
                        "name", s.name(),
                        "label", s.getLabel(),
                        "next", stateMachine.allowedNext(s).stream()
                                .map(ApplicationStatus::name).collect(Collectors.toList())))
                .collect(Collectors.toList());
        return Result.ok(Map.of("statuses", list));
    }
}
