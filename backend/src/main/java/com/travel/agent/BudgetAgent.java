package com.travel.agent;

import com.travel.ai.service.BudgetAiService;
import com.travel.model.ActivitySearchResult;
import com.travel.model.BudgetBreakdown;
import com.travel.model.FlightSearchResult;
import com.travel.model.HotelSearchResult;
import com.travel.model.PlanningState;
import com.travel.model.TravelPlanState;
import com.travel.model.UserPreferences;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;

@Component
public class BudgetAgent extends BaseAgent {

    private static final int MAX_PRESSURE = 2;
    private final BudgetAiService budgetAiService;

    public BudgetAgent(BudgetAiService budgetAiService) {
        this.budgetAiService = budgetAiService;
    }

    @Override
    protected void execute(TravelPlanState state) {
        evaluateAndAttach(state);
    }

    public void evaluateAndAttach(TravelPlanState state) {
        if (state.getPlanningState() == PlanningState.FAILED) {
            return;
        }

        UserPreferences preferences = state.getPreferences();
        if (preferences == null) {
            return;
        }

        BigDecimal budget = preferences.getBudget();
        BigDecimal flight = safeFlight(state.getFlightSearchResult());
        BigDecimal hotel = safeHotel(state.getHotelSearchResult());
        BigDecimal activity = safeActivity(state.getActivitySearchResult());
        BigDecimal total = flight.add(hotel).add(activity).setScale(2, RoundingMode.HALF_UP);
        boolean withinBudget = total.compareTo(budget) <= 0;

        BudgetBreakdown breakdown = BudgetBreakdown.builder()
                .flightCost(flight)
                .hotelCost(hotel)
                .activityCost(activity)
                .total(total)
                .budget(budget)
                .withinBudget(withinBudget)
                .suggestions(new ArrayList<>())
                .build();

        budgetAiService.suggest(state, breakdown)
                .ifPresentOrElse(aiSuggestions -> {
                    breakdown.setSuggestions(aiSuggestions);
                    log.info("Budget AI suggestions accepted: {}", aiSuggestions);
                }, () -> log.warn("Budget AI suggestions unavailable, leaving suggestions empty"));

        state.setBudgetBreakdown(breakdown);
        state.setPlanningState(PlanningState.BUDGET_EVALUATION);
        log.info("Budget evaluated: total={} budget={} within={}", total, budget, withinBudget);
    }

    @Override
    protected String summarizeOutput(TravelPlanState state) {
        if (state == null || state.getBudgetBreakdown() == null || state.getPlanningState() == PlanningState.FAILED) {
            return super.summarizeOutput(state);
        }
        BudgetBreakdown breakdown = state.getBudgetBreakdown();
        return "total=%s budget=%s withinBudget=%s suggestions=%d".formatted(
                breakdown.getTotal(),
                breakdown.getBudget(),
                breakdown.isWithinBudget(),
                breakdown.getSuggestions() == null ? 0 : breakdown.getSuggestions().size()
        );
    }

    private BigDecimal safeFlight(FlightSearchResult result) {
        return result != null && result.getTotalCost() != null ? result.getTotalCost() : BigDecimal.ZERO;
    }

    private BigDecimal safeHotel(HotelSearchResult result) {
        return result != null && result.getTotalCost() != null ? result.getTotalCost() : BigDecimal.ZERO;
    }

    private BigDecimal safeActivity(ActivitySearchResult result) {
        return result != null && result.getTotalCost() != null ? result.getTotalCost() : BigDecimal.ZERO;
    }

    public boolean applyProgressiveAdjustment(TravelPlanState state) {
        BudgetBreakdown breakdown = state.getBudgetBreakdown();
        if (breakdown != null && breakdown.isWithinBudget()) {
            return false;
        }

        int next = state.getBudgetPressureLevel() + 1;
        if (next > MAX_PRESSURE) {
            log.warn("Maximum budget pressure level reached, stop further adjustments");
            return false;
        }

        state.setBudgetPressureLevel(next);
        state.setPlanningState(PlanningState.BUDGET_ADJUSTMENT);
        log.info("Applied progressive budget adjustment, budgetPressureLevel={}", next);
        return true;
    }
}
