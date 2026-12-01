package com.offerflow.dto;

import lombok.Data;

/** 漏斗统计行：某阶段的到达数与转化率 */
@Data
public class FunnelStage {
    /** 阶段名：SAVED/APPLIED/WRITTEN_TEST/INTERVIEW/OFFER */
    private String stage;
    private Integer stageRank;
    /** 到达过该阶段（含更后阶段）的投递数 */
    private Integer reached;
    /** 上一阶段到达数，首阶段为 null */
    private Integer prevReached;
    /** 相对上一阶段的转化率（%），首阶段为 null */
    private Double convPct;
    /** 相对首阶段的整体转化率（%） */
    private Double overallPct;
}
