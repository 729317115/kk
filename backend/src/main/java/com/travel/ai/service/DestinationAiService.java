package com.travel.ai.service;

import com.travel.ai.dto.DestinationRecommendation;
import com.travel.model.Destination;
import com.travel.model.UserPreferences;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

@Service
public class DestinationAiService extends AbstractAiSupport {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE;

    public DestinationAiService(ObjectProvider<ChatModel> chatModelProvider,
                                com.fasterxml.jackson.databind.ObjectMapper objectMapper) {
        super(chatModelProvider, objectMapper, LoggerFactory.getLogger(DestinationAiService.class));
    }

    public Optional<Destination> recommend(UserPreferences preferences) {
        Optional<ChatModel> chatModel = chatModel();
        if (chatModel.isEmpty() || preferences == null) {
            return Optional.empty();
        }

        DestinationAssistant assistant = AiServices.create(DestinationAssistant.class, chatModel.get());
        try {
            String raw = assistant.recommend(toJson(new PreferencesView(
                    preferences.getBudget() != null ? preferences.getBudget().toPlainString() : null,
                    preferences.getStyle() != null ? preferences.getStyle().name() : null,
                    preferences.getStartDate() != null ? preferences.getStartDate().format(DATE_FORMATTER) : null,
                    preferences.getEndDate() != null ? preferences.getEndDate().format(DATE_FORMATTER) : null,
                    preferences.getDepartureCity(),
                    preferences.getTravelers(),
                    preferences.getInterests()
            )));
            DestinationRecommendation recommendation =
                    objectMapper.readValue(extractJson(raw), DestinationRecommendation.class);
            return Optional.of(Destination.builder()
                    .city(recommendation.getCity())
                    .country(recommendation.getCountry())
                    .description(recommendation.getDescription())
                    .highlights(recommendation.getHighlights() != null ? recommendation.getHighlights() : List.of())
                    .safetyScore(recommendation.getSafetyScore() != null ? recommendation.getSafetyScore() : 7.0)
                    .build());
        } catch (Exception e) {
            log.warn("Destination AI recommendation failed", e);
            return Optional.empty();
        }
    }

    interface DestinationAssistant {

        @SystemMessage("""
                You are a travel destination recommendation assistant.
                Return only valid JSON with these fields:
                city, country, description, highlights, safetyScore, reason.
                Choose exactly one destination that best matches the traveler.
                highlights should contain 3 to 5 short strings.
                Keep safetyScore between 0 and 10.
                Do not use markdown.
                """)
        @UserMessage("""
                User preferences JSON:
                {{preferencesJson}}
                """)
        String recommend(@V("preferencesJson") String preferencesJson);
    }

    private record PreferencesView(
            String budget,
            String style,
            String startDate,
            String endDate,
            String departureCity,
            int travelers,
            List<String> interests
    ) {
    }
}
