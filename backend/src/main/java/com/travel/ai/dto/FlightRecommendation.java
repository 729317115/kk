package com.travel.ai.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class FlightRecommendation {

    private List<FlightCandidate> flights;
    private String recommendedFlightNo;

    @Data
    public static class FlightCandidate {
        private String airline;
        private String flightNo;
        private BigDecimal price;
        private String duration;
        private Integer stops;
    }
}
