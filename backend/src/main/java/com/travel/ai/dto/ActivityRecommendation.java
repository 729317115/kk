package com.travel.ai.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class ActivityRecommendation {

    private List<ActivityDay> dayPlans;

    @Data
    public static class ActivityDay {
        private String date;
        private List<ActivityItem> activities;
    }

    @Data
    public static class ActivityItem {
        private String name;
        private String category;
        private BigDecimal price;
        private String duration;
        private String timeSlot;
    }
}
