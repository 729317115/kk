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
public class PlanningProgressEvent {

    private String eventId;
    private String taskId;
    private String type;
    private String name;
    private String status;
    private String summary;
    private String errorMessage;
    private OffsetDateTime occurredAt;
}
