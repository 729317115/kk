package com.travel.ai.service;

import com.travel.ai.dto.HotelRecommendation;
import com.travel.model.Destination;
import com.travel.model.Hotel;
import com.travel.model.HotelSearchResult;
import com.travel.model.UserPreferences;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

@Service
public class HotelAiService extends AbstractAiSupport {

    public HotelAiService(ObjectProvider<ChatModel> chatModelProvider,
                          com.fasterxml.jackson.databind.ObjectMapper objectMapper) {
        super(chatModelProvider, objectMapper, LoggerFactory.getLogger(HotelAiService.class));
    }

    public Optional<HotelSearchResult> recommend(UserPreferences preferences,
                                                 Destination destination,
                                                 int pressure,
                                                 List<Hotel> toolCandidates) {
        Optional<ChatModel> chatModel = chatModel();
        if (chatModel.isEmpty() || preferences == null || destination == null) {
            return Optional.empty();
        }

        HotelAssistant assistant = AiServices.create(HotelAssistant.class, chatModel.get());
        try {
            long nights = Math.max(1, ChronoUnit.DAYS.between(preferences.getStartDate(), preferences.getEndDate()));
            int travelers = Math.max(1, preferences.getTravelers());
            int rooms = Math.max(1, (travelers + 1) / 2);
            HotelRequest request = new HotelRequest(destination.getCity(), preferences.getStyle() != null ? preferences.getStyle().name() : null,
                    travelers, rooms, nights, pressure, toolCandidates);
            String raw = assistant.recommend(toJson(request));
            HotelRecommendation recommendation =
                    objectMapper.readValue(extractJson(raw), HotelRecommendation.class);
            return Optional.of(toSearchResult(recommendation, nights, rooms));
        } catch (Exception e) {
            log.warn("Hotel AI recommendation failed, fallback to rule-based scoring", e);
            return Optional.empty();
        }
    }

    private HotelSearchResult toSearchResult(HotelRecommendation recommendation, long nights, int rooms) {
        if (recommendation == null || recommendation.getHotels() == null || recommendation.getHotels().isEmpty()) {
            throw new IllegalArgumentException("Hotel recommendation is empty");
        }

        List<Hotel> hotels = recommendation.getHotels().stream()
                .map(candidate -> Hotel.builder()
                        .name(candidate.getName())
                        .city(candidate.getCity())
                        .starRating(candidate.getStarRating() != null ? candidate.getStarRating() : 3)
                        .pricePerNight(candidate.getPricePerNight())
                        .amenities(candidate.getAmenities())
                        .build())
                .toList();

        Hotel recommended = hotels.stream()
                .filter(hotel -> hotel.getName() != null
                        && hotel.getName().equalsIgnoreCase(recommendation.getRecommendedName()))
                .findFirst()
                .orElse(hotels.getFirst());

        BigDecimal totalCost = recommended.getPricePerNight()
                .multiply(BigDecimal.valueOf(nights))
                .multiply(BigDecimal.valueOf(rooms))
                .setScale(2, RoundingMode.HALF_UP);

        return HotelSearchResult.builder()
                .hotels(hotels)
                .recommended(recommended)
                .totalCost(totalCost)
                .build();
    }

    interface HotelAssistant {

        @SystemMessage("""
                You are a hotel recommendation agent.
                Prefer the provided toolCandidates when they are available.
                Return only valid JSON with fields: hotels, recommendedName.
                hotels must contain exactly 3 items.
                Each hotel item must include name, city, starRating, pricePerNight, amenities.
                pricePerNight is a numeric CNY amount.
                recommendedName must match one of the returned hotels.
                Do not use markdown.
                """)
        @UserMessage("""
                Hotel request JSON:
                {{requestJson}}
                """)
        String recommend(@V("requestJson") String requestJson);
    }

    private record HotelRequest(
            String city,
            String style,
            int travelers,
            int rooms,
            long nights,
            int budgetPressureLevel,
            List<Hotel> toolCandidates
    ) {
    }
}
