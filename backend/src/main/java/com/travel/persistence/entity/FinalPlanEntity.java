package com.travel.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

@Getter
@Setter
@TableName("final_plan")
public class FinalPlanEntity {

    @TableId
    private String taskId;
    private String sessionId;
    private String planningState;
    private OffsetDateTime createdAt;
    private String planJson;
}
