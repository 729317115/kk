package com.travel.agent;

import com.travel.ai.dto.PreferenceEnrichment;
import com.travel.ai.service.PreferenceAiService;
import com.travel.model.PlanningState;
import com.travel.model.TravelPlanState;
import com.travel.model.TravelStyle;
import com.travel.model.UserPreferences;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@Component
public class PreferenceAgent extends BaseAgent {

    private final PreferenceAiService preferenceAiService;

    public PreferenceAgent(PreferenceAiService preferenceAiService) {
        this.preferenceAiService = preferenceAiService;
    }

    @Override
    protected void execute(TravelPlanState state) {
        UserPreferences preferences = state.getPreferences();
        if (preferences == null) {
            fail(state, "Missing user preferences");
            return;
        }
        if (preferences.getBudget() == null || preferences.getBudget().compareTo(BigDecimal.ZERO) <= 0) {
            fail(state, "Budget must be positive");
            return;
        }
        if (preferences.getStartDate() == null || preferences.getEndDate() == null) {
            fail(state, "Travel dates are required");
            return;
        }
        if (preferences.getEndDate().isBefore(preferences.getStartDate())) {
            fail(state, "End date must not be before start date");
            return;
        }
        if (preferences.getTravelers() < 1) {
            fail(state, "At least one traveler is required");
            return;
        }
        if (preferences.getDepartureCity() == null || preferences.getDepartureCity().isBlank()) {
            fail(state, "Departure city is required");
            return;
        }

        long tripDays = ChronoUnit.DAYS.between(preferences.getStartDate(), preferences.getEndDate());
        if (tripDays < 1) {
            fail(state, "Trip must be at least one day");
            return;
        }

        if (preferences.getInterests() == null) {
            preferences.setInterests(new ArrayList<>());
        }

        boolean styleMissing = preferences.getStyle() == null;
        boolean interestsMissing = preferences.getInterests().isEmpty();
        preferenceAiService.enrich(preferences)
                .ifPresent(enrichment -> applyAiEnrichment(preferences, enrichment, styleMissing, interestsMissing));

        if (preferences.getStyle() == null) {
            fail(state, "Preference AI could not determine travel style");
            return;
        }
        if (preferences.getInterests().isEmpty()) {
            fail(state, "Preference AI could not determine interests");
            return;
        }

        state.setPlanningState(PlanningState.PREFERENCES_READY);
    }

    @Override
    protected String summarizeOutput(TravelPlanState state) {
        if (state == null || state.getPreferences() == null) {
            return super.summarizeOutput(state);
        }
        UserPreferences preferences = state.getPreferences();
        if (state.getPlanningState() == PlanningState.FAILED) {
            return super.summarizeOutput(state);
        }
        return "style=%s interests=%s".formatted(preferences.getStyle(), preferences.getInterests());
    }

    private void applyAiEnrichment(UserPreferences preferences,
                                   PreferenceEnrichment enrichment,
                                   boolean styleMissing,
                                   boolean interestsMissing) {
        if (styleMissing && enrichment.getStyle() != null) {
            try {
                preferences.setStyle(TravelStyle.valueOf(enrichment.getStyle()));
                log.info("Preference AI selected style {}", preferences.getStyle());
            } catch (IllegalArgumentException ignored) {
                log.warn("Preference AI returned unknown style {}", enrichment.getStyle());
            }
        }

        if (interestsMissing && enrichment.getInterests() != null && !enrichment.getInterests().isEmpty()) {
            preferences.setInterests(new ArrayList<>(enrichment.getInterests()));
            log.info("Preference AI enriched interests {}", preferences.getInterests());
        }
    }

    private void fail(TravelPlanState state, String message) {
        log.warn("Preference validation failed: {}", message);
        state.setPlanningState(PlanningState.FAILED);
        state.setErrorMessage(message);
    }
}
