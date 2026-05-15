package com.travel.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

@Getter
@Setter
@TableName("agent_execution_record")
public class AgentExecutionRecordEntity {

    @TableId
    private String executionId;
    private String taskId;
    private String agentName;
    private String status;
    private String planningStateBefore;
    private String planningStateAfter;
    private String inputSummary;
    private String outputSummary;
    private String errorMessage;
    private OffsetDateTime startedAt;
    private OffsetDateTime endedAt;
    private long latencyMs;
    private String recordJson;
}
