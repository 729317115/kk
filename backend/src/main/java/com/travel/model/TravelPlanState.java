package com.travel.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 贯穿流水线的共享上下文（类似「黑板模式 / Shared Context」）。
 * <p>
 * 面试 talking point：
 * <ul>
 *     <li>各 Agent 只读写自己负责的字段，并行阶段（航班/酒店/活动）互不覆盖，保证线程安全；</li>
 *     <li>{@code budgetPressureLevel} 由 BudgetAgent 递增，驱动 mock 数据逐轮降价，演示「反馈循环」；</li>
 *     <li>状态机字段 {@link #planningState} 用于可观测性与调试。</li>
 * </ul>
 * </p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TravelPlanState {

    private UserPreferences preferences;
    private Destination selectedDestination;

    private FlightSearchResult flightSearchResult;
    private HotelSearchResult hotelSearchResult;
    private ActivitySearchResult activitySearchResult;

    private BudgetBreakdown budgetBreakdown;

    private PlanningState planningState;

    @Builder.Default
    private List<AgentExecutionRecord> agentExecutions = Collections.synchronizedList(new ArrayList<>());

    @Builder.Default
    private List<ToolExecutionRecord> toolExecutions = Collections.synchronizedList(new ArrayList<>());

    @Builder.Default
    private List<SupervisorDecision> supervisorDecisions = Collections.synchronizedList(new ArrayList<>());

    private PlanEvaluation planEvaluation;

    /** 预算循环当前轮次（0-based） */
    private int adjustmentRound;

    /**
     * 预算压力等级：0 正常检索，1 适度降级，2 强降级（更多经停、低星酒店、减少付费活动等 mock 行为）。
     */
    @Builder.Default
    private int budgetPressureLevel = 0;

    /** 人类可读的错误信息（如校验失败） */
    private String errorMessage;
    public void addAgentExecution(AgentExecutionRecord record) {
        if (agentExecutions == null) {
            agentExecutions = Collections.synchronizedList(new ArrayList<>());
        }
        agentExecutions.add(record);
    }

    public void addToolExecution(ToolExecutionRecord record) {
        if (toolExecutions == null) {
            toolExecutions = Collections.synchronizedList(new ArrayList<>());
        }
        toolExecutions.add(record);
    }

    public void addSupervisorDecision(SupervisorDecision decision) {
        if (supervisorDecisions == null) {
            supervisorDecisions = Collections.synchronizedList(new ArrayList<>());
        }
        supervisorDecisions.add(decision);
    }
}
