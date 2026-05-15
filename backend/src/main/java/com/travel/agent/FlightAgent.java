package com.travel.agent;

import com.travel.ai.service.FlightAiService;
import com.travel.model.Destination;
import com.travel.model.Flight;
import com.travel.model.FlightSearchResult;
import com.travel.model.PlanningState;
import com.travel.model.TravelPlanState;
import com.travel.model.UserPreferences;
import com.travel.tool.FlightSearchTool;
import com.travel.tool.ToolCallingService;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Component
public class FlightAgent extends BaseAgent {

    private final FlightAiService flightAiService;
    private final ToolCallingService toolCallingService;
    private final FlightSearchTool flightSearchTool;

    public FlightAgent(FlightAiService flightAiService,
                       ToolCallingService toolCallingService,
                       FlightSearchTool flightSearchTool) {
        this.flightAiService = flightAiService;
        this.toolCallingService = toolCallingService;
        this.flightSearchTool = flightSearchTool;
    }

    @Override
    protected void execute(TravelPlanState state) {
        if (state.getPlanningState() == PlanningState.FAILED) {
            return;
        }

        UserPreferences preferences = state.getPreferences();
        Destination destination = state.getSelectedDestination();
        if (preferences == null || destination == null) {
            fail(state, "Flight AI requires preferences and destination");
            return;
        }

        List<Flight> toolCandidates = toolCallingService.call(
                flightSearchTool,
                new FlightSearchTool.Input(preferences, destination, state.getBudgetPressureLevel()),
                state
        );
        flightAiService.recommend(preferences, destination, state.getBudgetPressureLevel(), toolCandidates)
                .ifPresentOrElse(result -> {
                    state.setFlightSearchResult(result);
                    log.info("Flight AI recommendation accepted: {}", result.getRecommended().getFlightNo());
                }, () -> fallbackWithToolCandidates(state, preferences, toolCandidates));
    }

    private void fallbackWithToolCandidates(TravelPlanState state, UserPreferences preferences, List<Flight> toolCandidates) {
        if (toolCandidates == null || toolCandidates.isEmpty()) {
            fail(state, "Flight AI recommendation failed and tool candidates are empty");
            return;
        }
        Flight recommended = toolCandidates.stream()
                .filter(flight -> flight.getPrice() != null)
                .min((left, right) -> left.getPrice().compareTo(right.getPrice()))
                .orElse(toolCandidates.getFirst());
        BigDecimal totalCost = recommended.getPrice()
                .multiply(BigDecimal.valueOf(2L * Math.max(1, preferences.getTravelers())))
                .setScale(2, RoundingMode.HALF_UP);
        state.setFlightSearchResult(FlightSearchResult.builder()
                .flights(toolCandidates)
                .recommended(recommended)
                .totalCost(totalCost)
                .degraded(true)
                .degradationReason("Flight AI failed; used cheapest flight from flight-search-tool")
                .build());
        markDegraded("Flight AI failed; used cheapest flight from flight-search-tool");
        log.warn("Flight AI failed, degraded to tool candidate: {}", recommended.getFlightNo());
    }

    @Override
    protected String summarizeOutput(TravelPlanState state) {
        if (state == null || state.getFlightSearchResult() == null || state.getPlanningState() == PlanningState.FAILED) {
            return super.summarizeOutput(state);
        }
        return "recommendedFlight=%s totalCost=%s candidates=%d".formatted(
                state.getFlightSearchResult().getRecommended().getFlightNo(),
                state.getFlightSearchResult().getTotalCost(),
                state.getFlightSearchResult().getFlights().size()
        );
    }

    private void fail(TravelPlanState state, String message) {
        log.warn(message);
        state.setPlanningState(PlanningState.FAILED);
        state.setErrorMessage(message);
    }
}
