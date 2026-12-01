package com.offerflow.controller;

import com.offerflow.common.Result;
import com.offerflow.dto.FunnelStage;
import com.offerflow.dto.WeeklySummary;
import com.offerflow.mapper.StatsMapper;
import com.offerflow.security.UserContext;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/stats")
@RequiredArgsConstructor
public class StatsController {

    private final StatsMapper statsMapper;

    /** 投递漏斗：各阶段到达数 + 逐级转化率 */
    @GetMapping("/funnel")
    public Result<List<FunnelStage>> funnel() {
        return Result.ok(statsMapper.funnel(UserContext.currentUserId()));
    }

    /** 网页版周报：近 7 天新增投递 + 每条投递的净变化（周初→当前），无动静的不出现 */
    @GetMapping("/weekly")
    public Result<WeeklySummary> weekly() {
        Long userId = UserContext.currentUserId();
        LocalDateTime since = LocalDateTime.now().minusDays(7);
        WeeklySummary s = new WeeklySummary();
        s.setSince(since);
        s.setNewApplications(statsMapper.weeklyNew(userId, since));

        // 原始事件按时间倒序；聚合为每条投递一行：首见的是最新事件（定当前状态），
        // 之后每见更早的事件就刷新周初状态并累计次数。本周新建的已在"新增"里，跳过。
        Set<Long> newIds = s.getNewApplications().stream()
                .map(WeeklySummary.NewItem::getApplicationId).collect(Collectors.toSet());
        Map<Long, WeeklySummary.Change> agg = new LinkedHashMap<>();
        for (WeeklySummary.Change c : statsMapper.weeklyChanges(userId, since)) {
            if (newIds.contains(c.getApplicationId())) {
                continue;
            }
            WeeklySummary.Change a = agg.get(c.getApplicationId());
            if (a == null) {
                c.setTransitionCount(1);
                agg.put(c.getApplicationId(), c);
            } else {
                a.setFromStatus(c.getFromStatus());
                a.setTransitionCount(a.getTransitionCount() + 1);
            }
        }
        s.setChanges(new ArrayList<>(agg.values()));
        return Result.ok(s);
    }
}
