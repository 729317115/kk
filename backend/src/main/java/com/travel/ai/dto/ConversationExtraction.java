package com.travel.ai.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConversationExtraction {

    private BigDecimal budget;
    private String style;
    private String startDate;
    private String endDate;
    private String departureCity;
    private Integer travelers;

    @Builder.Default
    private List<String> interests = new ArrayList<>();

    @Builder.Default
    private List<String> missingFields = new ArrayList<>();

    private String assistantReply;
}
