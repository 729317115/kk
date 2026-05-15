package com.travel.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatPlanResponse {

    private String sessionId;
    private String status;
    private String reply;

    @Builder.Default
    private List<String> missingFields = new ArrayList<>();

    private UserPreferences preferences;
    private TravelPlanState plan;
}
