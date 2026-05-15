package com.travel.ai.service;

import com.travel.ai.dto.BudgetSuggestionResult;
import com.travel.model.BudgetBreakdown;
import com.travel.model.Destination;
import com.travel.model.TravelPlanState;
import com.travel.model.UserPreferences;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class BudgetAiService extends AbstractAiSupport {

    public BudgetAiService(ObjectProvider<ChatModel> chatModelProvider,
                           com.fasterxml.jackson.databind.ObjectMapper objectMapper) {
        super(chatModelProvider, objectMapper, LoggerFactory.getLogger(BudgetAiService.class));
    }

    public Optional<List<String>> suggest(TravelPlanState state, BudgetBreakdown breakdown) {
        Optional<ChatModel> chatModel = chatModel();
        if (chatModel.isEmpty() || state == null || breakdown == null) {
            return Optional.empty();
        }

        BudgetAssistant assistant = AiServices.create(BudgetAssistant.class, chatModel.get());
        try {
            UserPreferences preferences = state.getPreferences();
            Destination destination = state.getSelectedDestination();
            BudgetRequest request = new BudgetRequest(
                    preferences != null && preferences.getBudget() != null ? preferences.getBudget().toPlainString() : null,
                    destination != null ? destination.getCity() : null,
                    breakdown.getFlightCost().toPlainString(),
                    breakdown.getHotelCost().toPlainString(),
                    breakdown.getActivityCost().toPlainString(),
                    breakdown.getTotal().toPlainString(),
                    breakdown.isWithinBudget(),
                    state.getBudgetPressureLevel()
            );
            String raw = assistant.suggest(toJson(request));
            BudgetSuggestionResult result =
                    objectMapper.readValue(extractJson(raw), BudgetSuggestionResult.class);
            if (result.getSuggestions() == null || result.getSuggestions().isEmpty()) {
                return Optional.empty();
            }
            return Optional.of(result.getSuggestions());
        } catch (Exception e) {
            log.warn("Budget AI suggestion failed, fallback to static advice", e);
            return Optional.empty();
        }
    }

    interface BudgetAssistant {

        @SystemMessage("""
                You generate concise travel budget suggestions.
                Return only valid JSON with field suggestions.
                suggestions must contain 2 or 3 short strings.
                If the plan is already within budget, suggestions should confirm it and offer light optimization.
                Do not use markdown.
                """)
        @UserMessage("""
                Budget request JSON:
                {{requestJson}}
                """)
        String suggest(@V("requestJson") String requestJson);
    }

    private record BudgetRequest(
            String budget,
            String destinationCity,
            String flightCost,
            String hotelCost,
            String activityCost,
            String totalCost,
            boolean withinBudget,
            int budgetPressureLevel
    ) {
    }
}
