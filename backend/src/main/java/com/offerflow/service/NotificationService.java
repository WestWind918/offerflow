package com.offerflow.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.offerflow.common.BusinessException;
import com.offerflow.dto.NotificationConfirmRequest;
import com.offerflow.dto.ParsedNotification;
import com.offerflow.entity.Company;
import com.offerflow.entity.NotificationMessage;
import com.offerflow.entity.Position;
import com.offerflow.mapper.CompanyMapper;
import com.offerflow.mapper.NotificationMessageMapper;
import com.offerflow.mapper.PositionMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 校招通知解析：刻意用纯规则（正则 + 公司名词典）而非 LLM——
 * 群通知格式相对固定，规则零成本零延迟，解析不出的字段留空由人补，
 * "能用规则解决的不上模型"是这里的取舍。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    /** 行动时间：如 "12月3日 14:00" / "12.3 14点30" */
    private static final Pattern EVENT_TIME = Pattern.compile(
            "(\\d{1,2})\\s*[月.]\\s*(\\d{1,2})\\s*[日号]?\\s*(?:星期[一二三四五六日天])?\\s*(\\d{1,2})\\s*[点:：]\\s*(\\d{1,2})?");
    /** 截止时间：如 "截止12月10日" */
    private static final Pattern DEADLINE_KW = Pattern.compile(
            "截止(?:时间|日期)?[:：]?\\s*(\\d{1,2})[月.](\\d{1,2})[日号]");
    /** 截止时间变体：如 "12月10日前报名" */
    private static final Pattern DEADLINE_QIAN = Pattern.compile(
            "(\\d{1,2})[月.](\\d{1,2})[日号]\\s*(?:之前?|前)\\s*(?:截止|报名|投递|提交|完成)");
    /** 链接：允许 ASCII 点号（域名），只排除空白与中文标点 */
    private static final Pattern URL = Pattern.compile("https?://[^\\s，。;；,、]+");
    /** 岗位：优先 "岗位/职位：xxx"，兜底 "xxx实习(生)" */
    private static final Pattern POSITION_LABELED = Pattern.compile("(?:岗位|职位|招聘方向)[:：]\\s*([^\\s，。;；,、]{2,30})");
    private static final Pattern POSITION_SUFFIX = Pattern.compile("([\\u4e00-\\u9fa5A-Za-z0-9+/]{2,20}?(?:实习生|实习))(?=岗|职位|招聘|，|,|。|\\s|$)");

    private final NotificationMessageMapper notificationMapper;
    private final CompanyMapper companyMapper;
    private final PositionMapper positionMapper;
    private final ApplicationService applicationService;
    private final ObjectMapper objectMapper;

    /** 粘贴原文 → 规则解析 → 落库（processed=0） */
    public NotificationMessage parse(Long userId, String rawText) {
        if (rawText == null || rawText.isBlank()) {
            throw new BusinessException(400, "通知原文不能为空");
        }
        ParsedNotification parsed = extract(rawText);

        NotificationMessage msg = new NotificationMessage();
        msg.setUserId(userId);
        msg.setRawText(rawText);
        try {
            msg.setParsedResult(objectMapper.writeValueAsString(parsed));
        } catch (Exception e) {
            throw new BusinessException(500, "解析结果序列化失败");
        }
        msg.setScheduleTime(firstNonNull(parsed.getEventTime(), parsed.getDeadline()));
        msg.setProcessed(0);
        notificationMapper.insert(msg);
        return msg;
    }

    public List<NotificationMessage> list(Long userId, int limit) {
        return notificationMapper.selectList(
                Wrappers.<NotificationMessage>lambdaQuery()
                        .eq(NotificationMessage::getUserId, userId)
                        .orderByDesc(NotificationMessage::getCreatedAt)
                        .last("LIMIT " + Math.min(limit, 50)));
    }

    /** 用户确认（可修正）解析结果 → 建公司/岗位（不存在则创建）→ 建投递 */
    @Transactional(rollbackFor = Exception.class)
    public Long confirm(Long userId, Long messageId, NotificationConfirmRequest req) {
        NotificationMessage msg = notificationMapper.selectById(messageId);
        if (msg == null || !msg.getUserId().equals(userId)) {
            throw new BusinessException(404, "通知不存在");
        }
        if (req.getCompanyName() == null || req.getCompanyName().isBlank()
                || req.getPositionTitle() == null || req.getPositionTitle().isBlank()) {
            throw new BusinessException(400, "公司与岗位名称不能为空");
        }

        Long companyId = resolveCompany(req.getCompanyName().trim());
        Long positionId = resolvePosition(companyId, req.getPositionTitle().trim());

        // 可选：把通知原文存档为岗位 JD 正文，打通匹配分析/定制简历；已有 JD 不覆盖
        if (Boolean.TRUE.equals(req.getArchiveJd())) {
            Position pos = positionMapper.selectById(positionId);
            if (pos.getJdText() == null || pos.getJdText().isBlank()) {
                pos.setJdText(msg.getRawText());
                positionMapper.updateById(pos);
            }
        }

        Long applicationId = applicationService.create(userId, positionId);
        if (req.getDeadline() != null) {
            applicationService.updateDeadline(applicationId, req.getDeadline());
        }

        msg.setProcessed(1);
        notificationMapper.updateById(msg);
        return applicationId;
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

    private Long resolvePosition(Long companyId, String title) {
        Position exist = positionMapper.selectOne(
                Wrappers.<Position>lambdaQuery()
                        .eq(Position::getCompanyId, companyId)
                        .eq(Position::getTitle, title).last("LIMIT 1"));
        if (exist != null) {
            return exist.getId();
        }
        Position p = new Position();
        p.setCompanyId(companyId);
        p.setTitle(title);
        positionMapper.insert(p);
        return p.getId();
    }

    /** 括号兜底：如 "【快手】..."，词典匹配不到新公司时用它抽候选名 */
    private static final Pattern BRACKET = Pattern.compile("【([^】\\s]{2,24})】");

    /** 规则抽取：公司名先库里已有公司做词典匹配（最长优先），匹配不到再走【】括号兜底 */
    private ParsedNotification extract(String text) {
        ParsedNotification p = new ParsedNotification();

        List<Company> companies = companyMapper.selectList(
                Wrappers.<Company>lambdaQuery().select(Company::getId, Company::getName));
        companies.stream()
                .map(Company::getName)
                .filter(text::contains)
                .max((a, b) -> a.length() - b.length())
                .ifPresent(p::setCompany);
        if (p.getCompany() == null) {
            Matcher br = BRACKET.matcher(text);
            if (br.find()) {
                p.setCompany(br.group(1).trim());
            }
        }

        Matcher url = URL.matcher(text);
        if (url.find()) {
            p.setUrl(url.group());
        }
        Matcher labeled = POSITION_LABELED.matcher(text);
        Matcher suffix = POSITION_SUFFIX.matcher(text);
        if (labeled.find()) {
            p.setPosition(labeled.group(1));
        } else if (suffix.find()) {
            p.setPosition(suffix.group(1));
        }
        Matcher et = EVENT_TIME.matcher(text);
        if (et.find()) {
            p.setEventTime(toIso(et.group(1), et.group(2), et.group(3), et.group(4)).toString());
        }
        Matcher dl = DEADLINE_KW.matcher(text);
        boolean dlFound = dl.find();
        if (!dlFound) {
            dl = DEADLINE_QIAN.matcher(text);
            dlFound = dl.find();
        }
        if (dlFound) {
            p.setDeadline(toIso(dl.group(1), dl.group(2), null, null).toString());
        }
        return p;
    }

    /** 只有月日没有年份：默认今年；若已过去的月份（早于上月）视为明年 */
    private LocalDateTime toIso(String month, String day, String hour, String minute) {
        int m = Integer.parseInt(month);
        int d = Integer.parseInt(day);
        LocalDate today = LocalDate.now();
        int year = today.getYear();
        if (m < today.getMonthValue() - 1) {
            year++;
        }
        int h = hour == null ? 9 : Integer.parseInt(hour);
        int mi = minute == null ? 0 : Integer.parseInt(minute);
        return LocalDateTime.of(year, m, d, h, mi);
    }

    private LocalDateTime firstNonNull(String a, String b) {
        try {
            if (a != null) return LocalDateTime.parse(a);
            if (b != null) return LocalDateTime.parse(b);
        } catch (Exception ignore) {
            log.debug("schedule time 解析失败，留空由用户补填");
        }
        return null;
    }
}
