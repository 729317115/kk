package com.travel.agent;

import com.travel.ai.service.DestinationAiService;
import com.travel.model.PlanningState;
import com.travel.model.TravelPlanState;
import com.travel.model.UserPreferences;
import org.springframework.stereotype.Component;

@Component
public class DestinationAgent extends BaseAgent {

    private final DestinationAiService destinationAiService;

    public DestinationAgent(DestinationAiService destinationAiService) {
        this.destinationAiService = destinationAiService;
    }

    @Override
    protected void execute(TravelPlanState state) {
        if (state.getPlanningState() == PlanningState.FAILED) {
            return;
        }

        UserPreferences preferences = state.getPreferences();
        if (preferences == null) {
            fail(state, "Missing user preferences");
            return;
        }

        destinationAiService.recommend(preferences).ifPresentOrElse(destination -> {
            state.setSelectedDestination(destination);
            state.setPlanningState(PlanningState.DESTINATION_SELECTED);
            log.info("Destination AI recommendation accepted: {} ({})",
                    destination.getCity(), destination.getCountry());
        }, () -> fail(state, "Destination AI recommendation failed"));
    }

    @Override
    protected String summarizeOutput(TravelPlanState state) {
        if (state == null || state.getSelectedDestination() == null || state.getPlanningState() == PlanningState.FAILED) {
            return super.summarizeOutput(state);
        }
        return "destination=%s, %s safetyScore=%s".formatted(
                state.getSelectedDestination().getCity(),
                state.getSelectedDestination().getCountry(),
                state.getSelectedDestination().getSafetyScore()
        );
    }

    private void fail(TravelPlanState state, String message) {
        log.warn(message);
        state.setPlanningState(PlanningState.FAILED);
        state.setErrorMessage(message);
    }
}
