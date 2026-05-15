package com.travel.agent;

import com.travel.model.PlanningState;
import com.travel.model.SupervisorDecision;
import com.travel.model.TravelPlanState;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.List;

@Component
public class SupervisorAgent extends BaseAgent {

    private final ThreadLocal<String> currentPhase = new ThreadLocal<>();
    private final ThreadLocal<SupervisorDecision> lastDecision = new ThreadLocal<>();

    public void supervise(TravelPlanState state, String phase) {
        currentPhase.set(phase);
        try {
            run(state);
        } finally {
            currentPhase.remove();
            lastDecision.remove();
        }
    }

    @Override
    protected void execute(TravelPlanState state) {
        String phase = currentPhase.get();
        if (phase == null || phase.isBlank()) {
            phase = "UNKNOWN";
        }

        SupervisorDecision decision = decide(state, phase);
        state.addSupervisorDecision(decision);
        lastDecision.set(decision);
        log.info("Supervisor decision: phase={} decision={} nextAgents={}",
                decision.getPhase(), decision.getDecision(), decision.getNextAgents());
    }

    @Override
    protected String summarizeInput(TravelPlanState state) {
        return "phase=%s %s".formatted(currentPhase.get(), super.summarizeInput(state));
    }

    @Override
    protected String summarizeOutput(TravelPlanState state) {
        SupervisorDecision decision = lastDecision.get();
        if (decision == null) {
            return super.summarizeOutput(state);
        }
        return "decision=%s reason=%s nextAgents=%s".formatted(
                decision.getDecision(),
                decision.getReason(),
                decision.getNextAgents()
        );
    }

    private SupervisorDecision decide(TravelPlanState state, String phase) {
        if (state == null) {
            return decision(phase, "STOP", "Planning state is missing", List.of());
        }
        if (state.getPlanningState() == PlanningState.FAILED) {
            return decision(phase, "STOP", "Pipeline is already failed", List.of());
        }

        return switch (phase) {
            case "BEFORE_PREFERENCES" -> decision(phase, "RUN", "Need validate and enrich preferences", List.of("PreferenceAgent"));
            case "AFTER_PREFERENCES" -> decision(phase, "RUN", "Preferences are ready, select destination next", List.of("DestinationAgent"));
            case "AFTER_DESTINATION" -> decision(phase, "RUN", "Destination selected, execute tool-backed worker agents and budget loop",
                    List.of("FlightAgent", "HotelAgent", "ActivityAgent", "BudgetAgent"));
            case "BEFORE_EVALUATION" -> decision(phase, "RUN", "Planning finished, evaluate quality and risks", List.of("EvaluatorAgent"));
            default -> decision(phase, "CONTINUE", "No special routing rule matched", List.of());
        };
    }

    private SupervisorDecision decision(String phase, String decision, String reason, List<String> nextAgents) {
        return SupervisorDecision.builder()
                .phase(phase)
                .decision(decision)
                .reason(reason)
                .nextAgents(nextAgents)
                .decidedAt(OffsetDateTime.now())
                .build();
    }
}
