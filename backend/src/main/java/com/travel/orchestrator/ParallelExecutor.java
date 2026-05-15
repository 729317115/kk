package com.travel.orchestrator;

import com.travel.agent.ActivityAgent;
import com.travel.agent.FlightAgent;
import com.travel.agent.HotelAgent;
import com.travel.model.PlanningState;
import com.travel.model.TravelPlanState;
import com.travel.service.TaskExecutionContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

@Component
public class ParallelExecutor {

    private static final Logger log = LoggerFactory.getLogger(ParallelExecutor.class);

    private final FlightAgent flightAgent;
    private final HotelAgent hotelAgent;
    private final ActivityAgent activityAgent;
    private final Executor travelPlanningExecutor;

    public ParallelExecutor(
            FlightAgent flightAgent,
            HotelAgent hotelAgent,
            ActivityAgent activityAgent,
            @Qualifier("travelPlanningExecutor") Executor travelPlanningExecutor) {
        this.flightAgent = flightAgent;
        this.hotelAgent = hotelAgent;
        this.activityAgent = activityAgent;
        this.travelPlanningExecutor = travelPlanningExecutor;
    }

    public void runParallel(TravelPlanState state) {
        if (state.getPlanningState() == PlanningState.FAILED) {
            return;
        }
        state.setPlanningState(PlanningState.PARALLEL_SEARCH);
        log.info("CompletableFuture.allOf: starting Flight / Hotel / Activity agents");

        String taskId = TaskExecutionContext.currentTaskId().orElse(null);
        CompletableFuture<Void> fFlight = CompletableFuture.runAsync(
                wrapWithTaskContext(taskId, () -> flightAgent.run(state)), travelPlanningExecutor);
        CompletableFuture<Void> fHotel = CompletableFuture.runAsync(
                wrapWithTaskContext(taskId, () -> hotelAgent.run(state)), travelPlanningExecutor);
        CompletableFuture<Void> fActivity = CompletableFuture.runAsync(
                wrapWithTaskContext(taskId, () -> activityAgent.run(state)), travelPlanningExecutor);

        CompletableFuture.allOf(fFlight, fHotel, fActivity).join();
    }

    private Runnable wrapWithTaskContext(String taskId, Runnable runnable) {
        if (taskId == null || taskId.isBlank()) {
            return runnable;
        }
        return TaskExecutionContext.wrap(taskId, runnable);
    }
}
