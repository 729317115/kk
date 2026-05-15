package com.travel.ai.dto;

import lombok.Data;

import java.util.List;

/**
 * AI 返回的结构化目的地推荐。
 */
@Data
public class DestinationRecommendation {

    private String city;
    private String country;
    private String description;
    private List<String> highlights;
    private Double safetyScore;
    private String reason;
}
