package com.offerflow.controller;

import com.offerflow.common.Result;
import com.offerflow.entity.ResumeVersion;
import com.offerflow.security.UserContext;
import com.offerflow.service.LlmService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class LlmController {

    private final LlmService llmService;

    /** JD 一键建档：粘贴 JD 原文 → LLM 抽取 → 建 company/position（含 jd_text）；公司名可手填兜底 */
    @PostMapping("/positions/from-jd")
    public Result<Map<String, Object>> fromJd(@RequestBody Map<String, String> body) {
        return Result.ok(llmService.createFromJd(UserContext.currentUserId(),
                body.get("jdText"), body.get("jdUrl"), body.get("company")));
    }

    /** 匹配分析：该投递的 JD vs 事实库 */
    @PostMapping("/applications/{id}/match")
    public Result<Map<String, Object>> match(@PathVariable Long id) {
        return Result.ok(llmService.analyzeMatch(UserContext.currentUserId(), id));
    }

    /** 定制简历：事实库约束生成，落 resume_version */
    @PostMapping("/applications/{id}/resume-versions")
    public Result<Map<String, Object>> customize(@PathVariable Long id,
                                                 @RequestBody Map<String, Long> body) {
        return Result.ok(llmService.customizeResume(UserContext.currentUserId(), id, body.get("resumeId")));
    }

    @GetMapping("/resumes/{id}/versions")
    public Result<List<ResumeVersion>> versions(@PathVariable Long id) {
        return Result.ok(llmService.versionsOfResume(UserContext.currentUserId(), id));
    }
}
