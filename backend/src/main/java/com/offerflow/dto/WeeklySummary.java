package com.offerflow.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/** 网页版周报：近 7 天有动静的投递，没变化的不出现 */
@Data
public class WeeklySummary {

    private LocalDateTime since;
    /** 本周新增的投递（含所属公司/岗位） */
    private List<NewItem> newApplications;
    /** 本周发生的状态流转（老投递的进展变化） */
    private List<Change> changes;

    @Data
    public static class NewItem {
        private Long applicationId;
        private String company;
        private String position;
        private String status;
        private LocalDateTime createdAt;
    }

    /** 按投递聚合后的净变化：周初状态 → 当前状态 */
    @Data
    public static class Change {
        private Long applicationId;
        private String company;
        private String position;
        /** 本周第一次流转前的状态（周初状态） */
        private String fromStatus;
        /** 当前状态 */
        private String toStatus;
        /** 本周流转次数 */
        private Integer transitionCount;
        /** 最近一次流转的备注 */
        private String remark;
        private LocalDateTime at;
    }
}
