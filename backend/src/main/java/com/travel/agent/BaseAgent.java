package com.travel.agent;

import com.travel.model.AgentExecutionRecord;
import com.travel.model.PlanningState;
import com.travel.model.TravelPlanState;
import com.travel.model.UserPreferences;
import com.travel.service.PlanningProgressService;
import org.springframework.beans.factory.annotation.Autowired;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * Base class for all planning agents.
 * <p>
 * The template method records a durable execution trace for observability,
 * while subclasses only focus on their own business logic.
 * </p>
 */
public abstract class BaseAgent {

    protected final Logger log = LoggerFactory.getLogger(getClass());

    @Autowired(required = false)
    private PlanningProgressService planningProgressService;

    public final void run(TravelPlanState state) {
        String agentName = getClass().getSimpleName();
        PlanningState before = state != null ? state.getPlanningState() : null;
        String inputSummary = summarizeInput(state);
        OffsetDateTime startedAt = OffsetDateTime.now();
        String status = "SUCCESS";
        String errorMessage = null;

        AgentRunContext.clear();
        log.debug("Agent [{}] start, state={}", agentName, before);
        if (planningProgressService != null) {
            planningProgressService.agentStarted(agentName, inputSummary);
        }
        try {
            execute(state);
            if (state != null && state.getPlanningState() == PlanningState.FAILED) {
                status = "FAILED";
                errorMessage = state.getErrorMessage();
            }
            status = AgentRunContext.statusOverride().orElse(status);
            errorMessage = AgentRunContext.reason().orElse(errorMessage);
        } catch (RuntimeException e) {
            status = "ERROR";
            errorMessage = e.getMessage();
            if (state != null) {
                state.setPlanningState(PlanningState.FAILED);
                state.setErrorMessage(errorMessage);
            }
            throw e;
        } finally {
            OffsetDateTime endedAt = OffsetDateTime.now();
            if (state != null) {
                AgentExecutionRecord record = AgentExecutionRecord.builder()
                        .executionId(UUID.randomUUID().toString())
                        .agentName(agentName)
                        .status(status)
                        .planningStateBefore(before)
                        .planningStateAfter(state.getPlanningState())
                        .inputSummary(inputSummary)
                        .outputSummary(summarizeOutput(state))
                        .errorMessage(errorMessage)
                        .startedAt(startedAt)
                        .endedAt(endedAt)
                        .latencyMs(ChronoUnit.MILLIS.between(startedAt, endedAt))
                        .build();
                state.addAgentExecution(record);
                log.info("Agent execution recorded: agent={} status={} latencyMs={}",
                        agentName, status, record.getLatencyMs());
            }
            if (planningProgressService != null) {
                planningProgressService.agentFinished(agentName, status, summarizeOutput(state), errorMessage);
            }
            AgentRunContext.clear();
            log.debug("Agent [{}] finished", agentName);
        }
    }

    protected abstract void execute(TravelPlanState state);

    protected void markDegraded(String reason) {
        AgentRunContext.markDegraded(reason);
    }

    protected String summarizeInput(TravelPlanState state) {
        if (state == null || state.getPreferences() == null) {
            return "preferences=null";
        }
        UserPreferences preferences = state.getPreferences();
        return "departure=%s travelers=%d budget=%s dates=%s~%s pressure=%d".formatted(
                preferences.getDepartureCity(),
                preferences.getTravelers(),
                preferences.getBudget(),
                preferences.getStartDate(),
                preferences.getEndDate(),
                state.getBudgetPressureLevel()
        );
    }

    protected String summarizeOutput(TravelPlanState state) {
        if (state == null) {
            return "state=null";
        }
        if (state.getPlanningState() == PlanningState.FAILED) {
            return "failed: " + state.getErrorMessage();
        }
        return "state=" + state.getPlanningState();
    }
}
