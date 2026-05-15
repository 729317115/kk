package com.travel.agent;

import com.travel.ai.service.HotelAiService;
import com.travel.model.Destination;
import com.travel.model.Hotel;
import com.travel.model.HotelSearchResult;
import com.travel.model.PlanningState;
import com.travel.model.TravelPlanState;
import com.travel.model.UserPreferences;
import com.travel.tool.HotelSearchTool;
import com.travel.tool.ToolCallingService;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Component
public class HotelAgent extends BaseAgent {

    private final HotelAiService hotelAiService;
    private final ToolCallingService toolCallingService;
    private final HotelSearchTool hotelSearchTool;

    public HotelAgent(HotelAiService hotelAiService,
                      ToolCallingService toolCallingService,
                      HotelSearchTool hotelSearchTool) {
        this.hotelAiService = hotelAiService;
        this.toolCallingService = toolCallingService;
        this.hotelSearchTool = hotelSearchTool;
    }

    @Override
    protected void execute(TravelPlanState state) {
        if (state.getPlanningState() == PlanningState.FAILED) {
            return;
        }

        UserPreferences preferences = state.getPreferences();
        Destination destination = state.getSelectedDestination();
        if (preferences == null || destination == null) {
            fail(state, "Hotel AI requires preferences and destination");
            return;
        }

        List<Hotel> toolCandidates = toolCallingService.call(
                hotelSearchTool,
                new HotelSearchTool.Input(preferences, destination, state.getBudgetPressureLevel()),
                state
        );
        hotelAiService.recommend(preferences, destination, state.getBudgetPressureLevel(), toolCandidates)
                .ifPresentOrElse(result -> {
                    state.setHotelSearchResult(result);
                    log.info("Hotel AI recommendation accepted: {}", result.getRecommended().getName());
                }, () -> fallbackWithToolCandidates(state, preferences, toolCandidates));
    }

    private void fallbackWithToolCandidates(TravelPlanState state, UserPreferences preferences, List<Hotel> toolCandidates) {
        if (toolCandidates == null || toolCandidates.isEmpty()) {
            fail(state, "Hotel AI recommendation failed and tool candidates are empty");
            return;
        }
        Hotel recommended = toolCandidates.stream()
                .filter(hotel -> hotel.getPricePerNight() != null)
                .min((left, right) -> left.getPricePerNight().compareTo(right.getPricePerNight()))
                .orElse(toolCandidates.getFirst());
        long nights = Math.max(1, ChronoUnit.DAYS.between(preferences.getStartDate(), preferences.getEndDate()));
        int rooms = Math.max(1, (Math.max(1, preferences.getTravelers()) + 1) / 2);
        BigDecimal totalCost = recommended.getPricePerNight()
                .multiply(BigDecimal.valueOf(nights))
                .multiply(BigDecimal.valueOf(rooms))
                .setScale(2, RoundingMode.HALF_UP);
        state.setHotelSearchResult(HotelSearchResult.builder()
                .hotels(toolCandidates)
                .recommended(recommended)
                .totalCost(totalCost)
                .degraded(true)
                .degradationReason("Hotel AI failed; used cheapest hotel from hotel-search-tool")
                .build());
        markDegraded("Hotel AI failed; used cheapest hotel from hotel-search-tool");
        log.warn("Hotel AI failed, degraded to tool candidate: {}", recommended.getName());
    }

    @Override
    protected String summarizeOutput(TravelPlanState state) {
        if (state == null || state.getHotelSearchResult() == null || state.getPlanningState() == PlanningState.FAILED) {
            return super.summarizeOutput(state);
        }
        return "recommendedHotel=%s totalCost=%s candidates=%d".formatted(
                state.getHotelSearchResult().getRecommended().getName(),
                state.getHotelSearchResult().getTotalCost(),
                state.getHotelSearchResult().getHotels().size()
        );
    }

    private void fail(TravelPlanState state, String message) {
        log.warn(message);
        state.setPlanningState(PlanningState.FAILED);
        state.setErrorMessage(message);
    }
}
