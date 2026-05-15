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
public class ConversationMemory {

    private String sessionId;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    private UserPreferences preferences;
    private TravelPlanState lastPlan;

    @Builder.Default
    private List<ConversationTurn> turns = new ArrayList<>();
}
