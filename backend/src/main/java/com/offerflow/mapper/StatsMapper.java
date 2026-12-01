package com.offerflow.mapper;

import com.offerflow.dto.FunnelStage;
import com.offerflow.dto.WeeklySummary;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 漏斗统计：以"到达过的最高阶段"口径计算（当前状态与历史事件取最大），
 * 拒了再投、拒 offer 的记录不会虚增后段数据。
 * 转化率用窗口函数 LAG / FIRST_VALUE 在 SQL 层一次算完，不在 Java 里循环。
 */
public interface StatsMapper {

    @Select("""
            WITH reached AS (
              SELECT a.id AS app_id,
                     GREATEST(
                       CASE a.status WHEN 'APPLIED' THEN 1 WHEN 'WRITTEN_TEST' THEN 2
                                     WHEN 'INTERVIEW' THEN 3 WHEN 'OFFER' THEN 4 ELSE 0 END,
                       COALESCE(MAX(CASE e.to_status WHEN 'APPLIED' THEN 1 WHEN 'WRITTEN_TEST' THEN 2
                                     WHEN 'INTERVIEW' THEN 3 WHEN 'OFFER' THEN 4 ELSE 0 END), 0)
                     ) AS stage_rank
              FROM application a
              LEFT JOIN application_event e ON e.application_id = a.id
              WHERE a.user_id = #{userId}
              GROUP BY a.id, a.status
            ),
            stages AS (
              SELECT 'SAVED' AS stage, 0 AS stage_rank UNION ALL
              SELECT 'APPLIED', 1 UNION ALL
              SELECT 'WRITTEN_TEST', 2 UNION ALL
              SELECT 'INTERVIEW', 3 UNION ALL
              SELECT 'OFFER', 4
            ),
            funnel AS (
              SELECT s.stage, s.stage_rank, COUNT(r.app_id) AS reached
              FROM stages s
              LEFT JOIN reached r ON r.stage_rank >= s.stage_rank
              GROUP BY s.stage, s.stage_rank
            )
            SELECT stage,
                   stage_rank,
                   reached,
                   LAG(reached) OVER (ORDER BY stage_rank) AS prev_reached,
                   ROUND(100 * reached / NULLIF(LAG(reached) OVER (ORDER BY stage_rank), 0), 1) AS conv_pct,
                   ROUND(100 * reached / NULLIF(FIRST_VALUE(reached) OVER (ORDER BY stage_rank), 0), 1) AS overall_pct
            FROM funnel
            ORDER BY stage_rank
            """)
    List<FunnelStage> funnel(@Param("userId") Long userId);

    /** 近 7 天新建的投递 */
    @Select("""
            SELECT a.id AS application_id, c.name AS company, p.title AS position,
                   a.status, a.created_at
            FROM application a
            JOIN position p ON p.id = a.position_id
            JOIN company c ON c.id = p.company_id
            WHERE a.user_id = #{userId} AND a.created_at >= #{since}
            ORDER BY a.created_at DESC
            """)
    List<WeeklySummary.NewItem> weeklyNew(@Param("userId") Long userId,
                                          @Param("since") LocalDateTime since);

    /** 近 7 天发生的状态流转（事件表口径，老投递的进展都在这） */
    @Select("""
            SELECT e.application_id, c.name AS company, p.title AS position,
                   e.from_status, e.to_status, e.remark, e.created_at AS at
            FROM application_event e
            JOIN application a ON a.id = e.application_id
            JOIN position p ON p.id = a.position_id
            JOIN company c ON c.id = p.company_id
            WHERE a.user_id = #{userId} AND e.created_at >= #{since}
            ORDER BY e.created_at DESC, e.id DESC
            """)
    List<WeeklySummary.Change> weeklyChanges(@Param("userId") Long userId,
                                             @Param("since") LocalDateTime since);
}
