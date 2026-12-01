package com.offerflow.statemachine;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 投递状态：6 类状态，合法流转见 ApplicationStateMachine（共 12 种）。
 */
@Getter
@RequiredArgsConstructor
public enum ApplicationStatus {

    SAVED("已收藏"),
    APPLIED("已投递"),
    WRITTEN_TEST("笔试"),
    INTERVIEW("面试"),
    OFFER("Offer"),
    REJECTED("挂了");

    private final String label;
}
