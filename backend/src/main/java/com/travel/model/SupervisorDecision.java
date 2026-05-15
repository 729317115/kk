package com.travel.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SupervisorDecision {

    private String phase;
    private String decision;
    private String reason;
    private OffsetDateTime decidedAt;

    @Builder.Default
    private List<String> nextAgents = new ArrayList<>();
}
