package com.travel.ai.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class HotelRecommendation {

    private List<HotelCandidate> hotels;
    private String recommendedName;

    @Data
    public static class HotelCandidate {
        private String name;
        private String city;
        private Integer starRating;
        private BigDecimal pricePerNight;
        private List<String> amenities;
    }
}
