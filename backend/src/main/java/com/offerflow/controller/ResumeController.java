package com.offerflow.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.offerflow.common.BusinessException;
import com.offerflow.common.Result;
import com.offerflow.entity.Resume;
import com.offerflow.entity.ResumeFact;
import com.offerflow.entity.ResumeVersion;
import com.offerflow.mapper.ResumeFactMapper;
import com.offerflow.mapper.ResumeMapper;
import com.offerflow.mapper.ResumeVersionMapper;
import com.offerflow.security.UserContext;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 简历母版 + 经历事实库 CRUD（W5 LLM 链路的数据基础） */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ResumeController {

    private final ResumeMapper resumeMapper;
    private final ResumeFactMapper factMapper;
    private final ResumeVersionMapper versionMapper;

    // ---- 母版 ----

    @GetMapping("/resumes")
    public Result<List<Resume>> listResumes() {
        return Result.ok(resumeMapper.selectList(Wrappers.<Resume>lambdaQuery()
                .eq(Resume::getUserId, UserContext.currentUserId())
                .orderByDesc(Resume::getIsCurrent).orderByDesc(Resume::getId)));
    }

    @PostMapping("/resumes")
    public Result<Long> createResume(@RequestBody Resume resume) {
        require(resume.getTitle(), "母版名称不能为空");
        resume.setId(null);
        resume.setUserId(UserContext.currentUserId());
        resume.setIsCurrent(0);
        resumeMapper.insert(resume);
        return Result.ok(resume.getId());
    }

    @PutMapping("/resumes/{id}")
    public Result<Void> updateResume(@PathVariable Long id, @RequestBody Resume resume) {
        Resume db = requireOwnedResume(id);
        db.setTitle(resume.getTitle() == null ? db.getTitle() : resume.getTitle());
        db.setContent(resume.getContent());
        resumeMapper.updateById(db);
        return Result.ok();
    }

    @PostMapping("/resumes/{id}/current")
    public Result<Void> makeCurrent(@PathVariable Long id) {
        requireOwnedResume(id);
        Long userId = UserContext.currentUserId();
        resumeMapper.update(null, Wrappers.<Resume>lambdaUpdate()
                .set(Resume::getIsCurrent, 0).eq(Resume::getUserId, userId));
        resumeMapper.update(null, Wrappers.<Resume>lambdaUpdate()
                .set(Resume::getIsCurrent, 1).eq(Resume::getId, id));
        return Result.ok();
    }

    @DeleteMapping("/resumes/{id}")
    public Result<Void> deleteResume(@PathVariable Long id) {
        requireOwnedResume(id);
        resumeMapper.deleteById(id);
        return Result.ok();
    }

    // ---- 事实库 ----

    @GetMapping("/resume-facts")
    public Result<List<ResumeFact>> listFacts() {
        return Result.ok(factMapper.selectList(Wrappers.<ResumeFact>lambdaQuery()
                .eq(ResumeFact::getUserId, UserContext.currentUserId())
                .orderByAsc(ResumeFact::getCategory).orderByAsc(ResumeFact::getId)));
    }

    @PostMapping("/resume-facts")
    public Result<Long> createFact(@RequestBody ResumeFact fact) {
        require(fact.getTitle(), "条目标题不能为空");
        require(fact.getContent(), "事实描述不能为空");
        fact.setId(null);
        fact.setUserId(UserContext.currentUserId());
        fact.setCategory(fact.getCategory() == null ? "project" : fact.getCategory());
        factMapper.insert(fact);
        return Result.ok(fact.getId());
    }

    @PutMapping("/resume-facts/{id}")
    public Result<Void> updateFact(@PathVariable Long id, @RequestBody ResumeFact fact) {
        ResumeFact db = requireOwnedFact(id);
        db.setCategory(fact.getCategory() == null ? db.getCategory() : fact.getCategory());
        db.setTitle(fact.getTitle() == null ? db.getTitle() : fact.getTitle());
        db.setContent(fact.getContent() == null ? db.getContent() : fact.getContent());
        factMapper.updateById(db);
        return Result.ok();
    }

    @DeleteMapping("/resume-facts/{id}")
    public Result<Void> deleteFact(@PathVariable Long id) {
        requireOwnedFact(id);
        factMapper.deleteById(id);
        return Result.ok();
    }

    // ---- 定制版本 ----

    /** 手工微调 LLM 生成的定制版正文（归属经母版校验） */
    @PutMapping("/resume-versions/{id}")
    public Result<Void> updateVersion(@PathVariable Long id, @RequestBody ResumeVersion body) {
        ResumeVersion db = versionMapper.selectById(id);
        if (db == null) {
            throw new BusinessException(404, "定制版本不存在");
        }
        Resume resume = resumeMapper.selectById(db.getResumeId());
        if (resume == null || !resume.getUserId().equals(UserContext.currentUserId())) {
            throw new BusinessException(404, "定制版本不存在");
        }
        if (body.getContent() == null || body.getContent().isBlank()) {
            throw new BusinessException(400, "正文不能为空");
        }
        db.setContent(body.getContent());
        versionMapper.updateById(db);
        return Result.ok();
    }

    @DeleteMapping("/resume-versions/{id}")
    public Result<Void> deleteVersion(@PathVariable Long id) {
        ResumeVersion db = versionMapper.selectById(id);
        if (db == null) {
            throw new BusinessException(404, "定制版本不存在");
        }
        Resume resume = resumeMapper.selectById(db.getResumeId());
        if (resume == null || !resume.getUserId().equals(UserContext.currentUserId())) {
            throw new BusinessException(404, "定制版本不存在");
        }
        versionMapper.deleteById(id);
        return Result.ok();
    }

    private Resume requireOwnedResume(Long id) {
        Resume r = resumeMapper.selectById(id);
        if (r == null || !r.getUserId().equals(UserContext.currentUserId())) {
            throw new BusinessException(404, "简历母版不存在");
        }
        return r;
    }

    private ResumeFact requireOwnedFact(Long id) {
        ResumeFact f = factMapper.selectById(id);
        if (f == null || !f.getUserId().equals(UserContext.currentUserId())) {
            throw new BusinessException(404, "事实条目不存在");
        }
        return f;
    }

    private void require(String v, String msg) {
        if (v == null || v.isBlank()) {
            throw new BusinessException(400, msg);
        }
    }
}
