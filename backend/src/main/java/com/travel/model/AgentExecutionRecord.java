package com.travel.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AgentExecutionRecord {

    private String executionId;
    private String agentName;
    private String status;
    private PlanningState planningStateBefore;
    private PlanningState planningStateAfter;
    private String inputSummary;
    private String outputSummary;
    private String errorMessage;
    private OffsetDateTime startedAt;
    private OffsetDateTime endedAt;
    private long latencyMs;
}
