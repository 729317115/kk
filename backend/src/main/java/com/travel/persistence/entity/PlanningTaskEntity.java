package com.travel.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

@Getter
@Setter
@TableName("planning_task")
public class PlanningTaskEntity {

    @TableId
    private String taskId;
    private String taskType;
    private String status;
    private String requestSummary;
    private String errorMessage;
    private OffsetDateTime submittedAt;
    private OffsetDateTime startedAt;
    private OffsetDateTime completedAt;
    private long latencyMs;
    private String resultJson;
}
