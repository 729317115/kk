package com.travel.ai.service;

import com.travel.ai.dto.FlightRecommendation;
import com.travel.model.Destination;
import com.travel.model.Flight;
import com.travel.model.FlightSearchResult;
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
import java.util.List;
import java.util.Optional;

@Service
public class FlightAiService extends AbstractAiSupport {

    public FlightAiService(ObjectProvider<ChatModel> chatModelProvider,
                           com.fasterxml.jackson.databind.ObjectMapper objectMapper) {
        super(chatModelProvider, objectMapper, LoggerFactory.getLogger(FlightAiService.class));
    }

    public Optional<FlightSearchResult> recommend(UserPreferences preferences,
                                                  Destination destination,
                                                  int pressure,
                                                  List<Flight> toolCandidates) {
        Optional<ChatModel> chatModel = chatModel();
        if (chatModel.isEmpty() || preferences == null || destination == null) {
            return Optional.empty();
        }

        FlightAssistant assistant = AiServices.create(FlightAssistant.class, chatModel.get());
        try {
            FlightRequest request = new FlightRequest(
                    preferences.getDepartureCity(),
                    destination.getCity(),
                    preferences.getTravelers(),
                    pressure,
                    preferences.getBudget() != null ? preferences.getBudget().toPlainString() : null,
                    toolCandidates
            );
            String requestJson = toJson(request);


            String raw = assistant.recommend(requestJson);


            String normalizedJson = extractJson(raw);

            FlightRecommendation recommendation =
                    objectMapper.readValue(normalizedJson, FlightRecommendation.class);

            return Optional.of(toSearchResult(recommendation, Math.max(1, preferences.getTravelers())));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    private FlightSearchResult toSearchResult(FlightRecommendation recommendation, int travelers) {
        if (recommendation == null || recommendation.getFlights() == null || recommendation.getFlights().isEmpty()) {
            throw new IllegalArgumentException("Flight recommendation is empty");
        }

        List<Flight> flights = recommendation.getFlights().stream()
                .map(candidate -> Flight.builder()
                        .airline(candidate.getAirline())
                        .flightNo(candidate.getFlightNo())
                        .price(candidate.getPrice())
                        .duration(candidate.getDuration())
                        .stops(candidate.getStops() != null ? candidate.getStops() : 0)
                        .build())
                .toList();

        Flight recommended = flights.stream()
                .filter(flight -> flight.getFlightNo() != null
                        && flight.getFlightNo().equalsIgnoreCase(recommendation.getRecommendedFlightNo()))
                .findFirst()
                .orElse(flights.getFirst());

        BigDecimal totalCost = recommended.getPrice()
                .multiply(BigDecimal.valueOf(2L * travelers))
                .setScale(2, RoundingMode.HALF_UP);

        return FlightSearchResult.builder()
                .flights(flights)
                .recommended(recommended)
                .totalCost(totalCost)
                .build();
    }

    interface FlightAssistant {

        @SystemMessage("""
                You are a flight recommendation agent.
                Prefer the provided toolCandidates when they are available.
                Return only valid JSON with fields: flights, recommendedFlightNo.
                flights must contain exactly 3 items.
                Each flight item must include airline, flightNo, price, duration, stops.
                price is a numeric one-way price per person in CNY.
                recommendedFlightNo must match one of the returned flights.
                Do not use markdown.
                """)
        @UserMessage("""
                Flight request JSON:
                {{requestJson}}
                """)
        String recommend(@V("requestJson") String requestJson);
    }

    private record FlightRequest(
            String departureCity,
            String destinationCity,
            int travelers,
            int budgetPressureLevel,
            String totalBudget,
            List<Flight> toolCandidates
    ) {
    }
}
