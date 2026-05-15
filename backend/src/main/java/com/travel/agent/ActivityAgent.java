package com.travel.agent;

import com.travel.ai.service.ActivityAiService;
import com.travel.model.Activity;
import com.travel.model.ActivitySearchResult;
import com.travel.model.DayPlan;
import com.travel.model.Destination;
import com.travel.model.PlanningState;
import com.travel.model.TravelPlanState;
import com.travel.model.UserPreferences;
import com.travel.tool.ActivityCatalogTool;
import com.travel.tool.ToolCallingService;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Component
public class ActivityAgent extends BaseAgent {

    private final ActivityAiService activityAiService;
    private final ToolCallingService toolCallingService;
    private final ActivityCatalogTool activityCatalogTool;

    public ActivityAgent(ActivityAiService activityAiService,
                         ToolCallingService toolCallingService,
                         ActivityCatalogTool activityCatalogTool) {
        this.activityAiService = activityAiService;
        this.toolCallingService = toolCallingService;
        this.activityCatalogTool = activityCatalogTool;
    }

    @Override
    protected void execute(TravelPlanState state) {
        if (state.getPlanningState() == PlanningState.FAILED) {
            return;
        }

        UserPreferences preferences = state.getPreferences();
        Destination destination = state.getSelectedDestination();
        if (preferences == null || destination == null) {
            fail(state, "Activity AI requires preferences and destination");
            return;
        }

        List<Activity> toolCandidates = toolCallingService.call(
                activityCatalogTool,
                new ActivityCatalogTool.Input(preferences, destination, state.getBudgetPressureLevel()),
                state
        );
        activityAiService.plan(preferences, destination, state.getBudgetPressureLevel(), toolCandidates)
                .ifPresentOrElse(result -> {
                    state.setActivitySearchResult(result);
                    log.info("Activity AI plan accepted: days={} total={}",
                            result.getDayPlans().size(), result.getTotalCost());
                }, () -> fallbackWithToolCandidates(state, preferences, toolCandidates));
    }

    private void fallbackWithToolCandidates(TravelPlanState state, UserPreferences preferences, List<Activity> toolCandidates) {
        if (toolCandidates == null || toolCandidates.isEmpty()) {
            fail(state, "Activity AI planning failed and tool candidates are empty");
            return;
        }
        List<DayPlan> dayPlans = new ArrayList<>();
        LocalDate current = preferences.getStartDate();
        LocalDate end = preferences.getEndDate();
        int index = 0;
        while (current != null && end != null && !current.isAfter(end)) {
            List<Activity> activities = index < toolCandidates.size()
                    ? List.of(toolCandidates.get(index))
                    : List.of();
            BigDecimal dayCost = activities.stream()
                    .map(activity -> activity.getPrice() == null ? BigDecimal.ZERO : activity.getPrice())
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(2, RoundingMode.HALF_UP);
            dayPlans.add(DayPlan.builder()
                    .date(current)
                    .activities(activities)
                    .dayCost(dayCost)
                    .build());
            current = current.plusDays(1);
            index++;
        }
        BigDecimal totalCost = dayPlans.stream()
                .map(DayPlan::getDayCost)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        state.setActivitySearchResult(ActivitySearchResult.builder()
                .dayPlans(dayPlans)
                .totalCost(totalCost)
                .degraded(true)
                .degradationReason("Activity AI failed; generated simple itinerary from activity-catalog-tool")
                .build());
        markDegraded("Activity AI failed; generated simple itinerary from activity-catalog-tool");
        log.warn("Activity AI failed, degraded to tool activity catalog");
    }

    @Override
    protected String summarizeOutput(TravelPlanState state) {
        if (state == null || state.getActivitySearchResult() == null || state.getPlanningState() == PlanningState.FAILED) {
            return super.summarizeOutput(state);
        }
        return "activityDays=%d totalCost=%s".formatted(
                state.getActivitySearchResult().getDayPlans().size(),
                state.getActivitySearchResult().getTotalCost()
        );
    }

    private void fail(TravelPlanState state, String message) {
        log.warn(message);
        state.setPlanningState(PlanningState.FAILED);
        state.setErrorMessage(message);
    }
}
