package com.travel.ai.service;

import com.travel.ai.dto.ActivityRecommendation;
import com.travel.model.Activity;
import com.travel.model.ActivitySearchResult;
import com.travel.model.DayPlan;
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

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Service
public class ActivityAiService extends AbstractAiSupport {

    public ActivityAiService(ObjectProvider<ChatModel> chatModelProvider,
                             com.fasterxml.jackson.databind.ObjectMapper objectMapper) {
        super(chatModelProvider, objectMapper, LoggerFactory.getLogger(ActivityAiService.class));
    }

    public Optional<ActivitySearchResult> plan(UserPreferences preferences,
                                               Destination destination,
                                               int pressure,
                                               List<Activity> toolCandidates) {
        Optional<ChatModel> chatModel = chatModel();
        if (chatModel.isEmpty() || preferences == null || destination == null) {
            return Optional.empty();
        }

        ActivityAssistant assistant = AiServices.create(ActivityAssistant.class, chatModel.get());
        try {
            ActivityRequest request = new ActivityRequest(
                    destination.getCity(),
                    preferences.getStartDate() != null ? preferences.getStartDate().toString() : null,
                    preferences.getEndDate() != null ? preferences.getEndDate().toString() : null,
                    preferences.getInterests(),
                    pressure,
                    toolCandidates
            );
            String raw = assistant.plan(toJson(request));
            ActivityRecommendation recommendation =
                    objectMapper.readValue(extractJson(raw), ActivityRecommendation.class);
            return Optional.of(toSearchResult(recommendation));
        } catch (Exception e) {
            log.warn("Activity AI planning failed, fallback to rule-based generation", e);
            return Optional.empty();
        }
    }

    private ActivitySearchResult toSearchResult(ActivityRecommendation recommendation) {
        if (recommendation == null || recommendation.getDayPlans() == null || recommendation.getDayPlans().isEmpty()) {
            throw new IllegalArgumentException("Activity recommendation is empty");
        }

        List<DayPlan> dayPlans = recommendation.getDayPlans().stream()
                .map(day -> {
                    List<Activity> activities = day.getActivities().stream()
                            .map(item -> Activity.builder()
                                    .name(item.getName())
                                    .category(item.getCategory())
                                    .price(item.getPrice() != null ? item.getPrice() : BigDecimal.ZERO)
                                    .duration(item.getDuration())
                                    .timeSlot(item.getTimeSlot())
                                    .build())
                            .toList();

                    BigDecimal dayCost = activities.stream()
                            .map(Activity::getPrice)
                            .reduce(BigDecimal.ZERO, BigDecimal::add)
                            .setScale(2, RoundingMode.HALF_UP);

                    return DayPlan.builder()
                            .date(LocalDate.parse(day.getDate()))
                            .activities(activities)
                            .dayCost(dayCost)
                            .build();
                })
                .toList();

        BigDecimal totalCost = dayPlans.stream()
                .map(DayPlan::getDayCost)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        return ActivitySearchResult.builder()
                .dayPlans(dayPlans)
                .totalCost(totalCost)
                .build();
    }

    interface ActivityAssistant {

        @SystemMessage("""
                You are an activity planning agent.
                Prefer the provided toolCandidates when they are available, spreading them across days.
                Return only valid JSON with field dayPlans.
                dayPlans must contain one item per travel day.
                Each day plan must contain date and activities.
                Each activity must contain name, category, price, duration, timeSlot.
                price is a numeric CNY amount.
                Keep plans budget-aware when budgetPressureLevel is high.
                Do not use markdown.
                """)
        @UserMessage("""
                Activity request JSON:
                {{requestJson}}
                """)
        String plan(@V("requestJson") String requestJson);
    }

    private record ActivityRequest(
            String city,
            String startDate,
            String endDate,
            List<String> interests,
            int budgetPressureLevel,
            List<Activity> toolCandidates
    ) {
    }
}
