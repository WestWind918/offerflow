package com.offerflow.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.offerflow.common.BusinessException;
import com.offerflow.entity.Application;
import com.offerflow.entity.Company;
import com.offerflow.entity.Position;
import com.offerflow.entity.Resume;
import com.offerflow.entity.ResumeFact;
import com.offerflow.entity.ResumeVersion;
import com.offerflow.llm.LlmClient;
import com.offerflow.mapper.ApplicationMapper;
import com.offerflow.mapper.CompanyMapper;
import com.offerflow.mapper.PositionMapper;
import com.offerflow.mapper.ResumeFactMapper;
import com.offerflow.mapper.ResumeMapper;
import com.offerflow.mapper.ResumeVersionMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * JD 建档 / 匹配分析 / 定制简历。
 * 防幻觉三道防线（定制简历链路）：
 * 1) prompt 约束：事实库逐条带 [F:id] 编号注入，明令只允许引用清单内容；
 * 2) 输出校验：生成后扫描全部 [F:id] 引用，不在用户事实库 ID 集合内的直接剔除并计数；
 * 3) 可追溯：JD 快照、模型名、prompt 版本、差异摘要全部落库，出问题能定位到当时输入。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LlmService {

    private static final String PROMPT_VERSION = "v1";
    private static final Pattern FACT_REF = Pattern.compile("\\[F:(\\d+)]");

    // 本地兜底正则（与 NotificationService 同源）
    private static final Pattern BRACKET = Pattern.compile("【([^】\\s]{2,24})】");
    private static final Pattern POSITION_LABELED = Pattern.compile("(?:岗位|职位|招聘方向)[:：]\\s*([^\\s，。;；,、]{2,30})");
    private static final Pattern POSITION_SUFFIX = Pattern.compile("([\\u4e00-\\u9fa5A-Za-z0-9+/]{2,20}?(?:实习生|实习))(?=岗|职位|招聘|，|,|。|\\s|$)");

    private static final String JD_SYSTEM = """
            你是校招信息结构化助手。从用户给出的 JD 原文中抽取字段，只输出 JSON，不要任何解释：
            {"company":"公司名","title":"岗位名称（含'实习'字样）","tags":"逗号分隔标签，如 后端,实习,提前批"}
            company 和 title 必须从原文推断，即使没有明确的"公司："或"岗位："字样也要尽力推断。
            禁止编造原文中不存在的信息。
            """;

    private static final String MATCH_SYSTEM = """
            你是求职匹配分析师。对比 JD 要求与候选人事实库（真实经历），只输出 JSON，不要任何解释：
            {"score":0-100整数,"matched":["已满足的要求"],"gaps":["缺失或偏弱的要求"],"advice":["可执行的补强建议"]}
            评价只能基于给定材料，不得臆测候选人未提供的经历。
            """;

    private static final String CUSTOMIZE_SYSTEM = """
            你是简历定制助手。规则（违反即无效）：
            1. 只允许使用【事实清单】中的内容，每一条经历/技能都必须以 [F:编号] 结尾标注来源；
            2. 禁止新增、夸大、改写事实清单之外的任何经历或数据；
            3. 针对 JD 调整条目的顺序与详略，突出与 JD 匹配的事实；
            4. 输出 Markdown 格式的"实习定制版简历"正文，随后单独一行输出 DIFF: 一句话说明相对母版做了哪些取舍。
            """;

    private final LlmClient llm;
    private final ApplicationMapper applicationMapper;
    private final PositionMapper positionMapper;
    private final CompanyMapper companyMapper;
    private final ResumeMapper resumeMapper;
    private final ResumeFactMapper factMapper;
    private final ResumeVersionMapper versionMapper;
    private final ObjectMapper objectMapper;

    /**
     * JD 一键建档：LLM 抽取公司/岗位 → 建 company/position（jd_text 一并存）。
     * 容错优先级：
     *   公司名 = 用户手填 > LLM 抽取 > 【】括号正则；三者皆空才报错（提示补公司名）。
     *   岗位名 = LLM 抽取 > "岗位/职位："正则 > 含"实习"的行 > 首个非空行。
     * 从实习僧/BOSS 复制的正文常缺公司名（在 logo 区），故公司名允许手动补。
     */
    public Map<String, Object> createFromJd(Long userId, String jdText, String jdUrl, String companyHint) {
        requireConfigured();
        if (jdText == null || jdText.trim().length() < 30) {
            throw new BusinessException(400, "JD 原文太短，至少粘贴 30 字");
        }
        JsonNode node = chatJson(JD_SYSTEM, jdText);

        String company = firstNonBlank(companyHint, text(node, "company"), bracketCompany(jdText));
        String title = firstNonBlank(text(node, "title"), regexTitle(jdText), firstLineTitle(jdText));
        if (company == null) {
            throw new BusinessException(422, "没识别到公司名（招聘网站正文常不含公司名），请在下方补填公司名再提交");
        }
        if (title == null) {
            throw new BusinessException(422, "没识别到岗位名，请手动建档");
        }

        Long companyId = resolveCompany(company.trim());
        Position p = new Position();
        p.setCompanyId(companyId);
        p.setTitle(title.trim());
        p.setTags(text(node, "tags"));
        p.setJdUrl(jdUrl);
        p.setJdText(jdText);
        positionMapper.insert(p);
        return Map.of("positionId", p.getId(), "company", company.trim(), "title", title.trim());
    }

    private String bracketCompany(String text) {
        Matcher br = BRACKET.matcher(text);
        return br.find() ? br.group(1).trim() : null;
    }

    private String regexTitle(String text) {
        Matcher labeled = POSITION_LABELED.matcher(text);
        if (labeled.find()) return labeled.group(1);
        Matcher suffix = POSITION_SUFFIX.matcher(text);
        if (suffix.find()) return suffix.group(1);
        // 任意含"实习/实习生"的行
        for (String line : text.split("\\r?\\n")) {
            String s = line.trim();
            if (s.contains("实习") && s.length() <= 30) return s;
        }
        return null;
    }

    /** 最后兜底：取首个非空行作为岗位名（实习僧这类页面第一行通常就是岗位标题） */
    private String firstLineTitle(String text) {
        for (String line : text.split("\\r?\\n")) {
            String s = line.trim();
            if (!s.isEmpty()) {
                return s.length() > 30 ? s.substring(0, 30) : s;
            }
        }
        return null;
    }

    private String firstNonBlank(String... vals) {
        for (String v : vals) {
            if (v != null && !v.isBlank()) return v;
        }
        return null;
    }

    /** 匹配分析：JD 原文 vs 事实库 */
    public Map<String, Object> analyzeMatch(Long userId, Long applicationId) {
        requireConfigured();
        Position pos = positionOfApplication(applicationId, userId);
        if (pos.getJdText() == null || pos.getJdText().isBlank()) {
            throw new BusinessException(400, "该岗位没有 JD 正文：请先用「JD 建档」粘贴原文，或上传招聘简章附件");
        }
        List<ResumeFact> facts = factsOf(userId);
        if (facts.isEmpty()) {
            throw new BusinessException(400, "事实库为空：请先在「简历管理」录入真实经历");
        }
        JsonNode node = chatJson(MATCH_SYSTEM, "【JD 原文】\n" + pos.getJdText() + "\n\n【候选人事实库】\n" + factList(facts));
        int score = Math.max(0, Math.min(100, node.path("score").asInt(-1)));
        return Map.of(
                "score", score,
                "matched", strArray(node, "matched"),
                "gaps", strArray(node, "gaps"),
                "advice", strArray(node, "advice"),
                "model", llm.model());
    }

    /** 定制简历：事实清单注入 → 生成 → 引用校验 → 落库 */
    public Map<String, Object> customizeResume(Long userId, Long applicationId, Long resumeId) {
        requireConfigured();
        Position pos = positionOfApplication(applicationId, userId);
        if (pos.getJdText() == null || pos.getJdText().isBlank()) {
            throw new BusinessException(400, "该岗位没有 JD 正文，无法定制");
        }
        Resume resume = resumeMapper.selectById(resumeId);
        if (resume == null || !resume.getUserId().equals(userId)) {
            throw new BusinessException(404, "简历母版不存在");
        }
        List<ResumeFact> facts = factsOf(userId);
        if (facts.isEmpty()) {
            throw new BusinessException(400, "事实库为空：定制简历只允许基于真实经历");
        }
        Set<Long> factIds = facts.stream().map(ResumeFact::getId).collect(Collectors.toSet());

        String userPrompt = "【JD 原文】\n" + pos.getJdText()
                + "\n\n【简历母版】\n" + (resume.getContent() == null ? "" : resume.getContent())
                + "\n\n【事实清单】\n" + factListWithIds(facts);
        String raw = llm.chat(CUSTOMIZE_SYSTEM, userPrompt);

        // 防线二：所有 [F:id] 必须存在于用户事实库，未知引用剔除并计数
        int stripped = 0;
        Matcher m = FACT_REF.matcher(raw);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            long id = Long.parseLong(m.group(1));
            if (!factIds.contains(id)) {
                stripped++;
                m.appendReplacement(sb, "[已剔除-无此事实]");
            }
        }
        m.appendTail(sb);
        String content = sb.toString();
        if (content.replaceAll("\\[F:\\d+]", "").equals(content)) {
            // 一个合法引用都没有 → 拒绝入库
            throw new BusinessException(422, "生成结果未引用任何事实条目，疑似幻觉，已拒绝保存");
        }
        if (stripped > 0) {
            log.warn("定制简历剔除 {} 个幻觉事实引用（user={}, app={}）", stripped, userId, applicationId);
        }

        String diff = "（未提供 DIFF 摘要）";
        Matcher dm = Pattern.compile("(?m)^DIFF:\\s*(.+)$").matcher(content);
        if (dm.find()) {
            diff = dm.group(1).trim();
            content = content.replace(dm.group(0), "").trim();
        }

        ResumeVersion v = new ResumeVersion();
        v.setResumeId(resumeId);
        v.setApplicationId(applicationId);
        v.setJdSnapshot(pos.getJdText());           // 防线三：可追溯
        v.setModel(llm.model());
        v.setPromptVersion(PROMPT_VERSION);
        v.setDiffSummary(diff + (stripped > 0 ? "；剔除幻觉引用 " + stripped + " 处" : ""));
        v.setContent(content);
        versionMapper.insert(v);
        return Map.of("versionId", v.getId(), "diffSummary", v.getDiffSummary(),
                "strippedRefs", stripped, "content", content);
    }

    public List<ResumeVersion> versionsOfResume(Long userId, Long resumeId) {
        Resume resume = resumeMapper.selectById(resumeId);
        if (resume == null || !resume.getUserId().equals(userId)) {
            throw new BusinessException(404, "简历母版不存在");
        }
        return versionMapper.selectList(Wrappers.<ResumeVersion>lambdaQuery()
                .eq(ResumeVersion::getResumeId, resumeId)
                .orderByDesc(ResumeVersion::getId));
    }

    // ---- helpers ----

    private void requireConfigured() {
        if (!llm.configured()) {
            throw new BusinessException(503, "LLM 未配置：请在项目根 .env 填入 LLM_API_KEY 后重启后端");
        }
    }

    private JsonNode chatJson(String system, String user) {
        String raw = llm.chat(system, user);
        int s = raw.indexOf('{');
        int e = raw.lastIndexOf('}');
        if (s < 0 || e <= s) {
            throw new BusinessException(502, "LLM 未返回 JSON，请重试");
        }
        try {
            return objectMapper.readTree(raw.substring(s, e + 1));
        } catch (Exception ex) {
            throw new BusinessException(502, "LLM 返回的 JSON 无法解析");
        }
    }

    private Position positionOfApplication(Long applicationId, Long userId) {
        Application app = applicationMapper.selectById(applicationId);
        if (app == null || !app.getUserId().equals(userId)) {
            throw new BusinessException(404, "投递记录不存在");
        }
        Position pos = positionMapper.selectById(app.getPositionId());
        if (pos == null) {
            throw new BusinessException(404, "岗位不存在");
        }
        return pos;
    }

    private List<ResumeFact> factsOf(Long userId) {
        return factMapper.selectList(Wrappers.<ResumeFact>lambdaQuery()
                .eq(ResumeFact::getUserId, userId)
                .orderByAsc(ResumeFact::getId));
    }

    private String factList(List<ResumeFact> facts) {
        return facts.stream()
                .map(f -> "- [" + f.getCategory() + "] " + f.getTitle() + "：" + f.getContent())
                .collect(Collectors.joining("\n"));
    }

    private String factListWithIds(List<ResumeFact> facts) {
        return facts.stream()
                .map(f -> "[F:" + f.getId() + "]（" + f.getCategory() + "）" + f.getTitle() + "：" + f.getContent())
                .collect(Collectors.joining("\n"));
    }

    private String text(JsonNode node, String field) {
        JsonNode v = node.path(field);
        return v.isTextual() ? v.asText() : null;
    }

    private List<String> strArray(JsonNode node, String field) {
        List<String> out = new ArrayList<>();
        node.path(field).forEach(x -> out.add(x.asText()));
        return out;
    }

    private Long resolveCompany(String name) {
        Company exist = companyMapper.selectOne(
                Wrappers.<Company>lambdaQuery().eq(Company::getName, name).last("LIMIT 1"));
        if (exist != null) {
            return exist.getId();
        }
        Company c = new Company();
        c.setName(name);
        companyMapper.insert(c);
        return c.getId();
    }
}
