package com.travel.tool;

import com.travel.model.ToolExecutionRecord;
import com.travel.model.TravelPlanState;
import com.travel.service.PlanningProgressService;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Service
public class ToolCallingService {

    private final PlanningProgressService planningProgressService;

    public ToolCallingService(PlanningProgressService planningProgressService) {
        this.planningProgressService = planningProgressService;
    }

    public <I, O> O call(TravelTool<I, O> tool, I input, TravelPlanState state) {
        OffsetDateTime startedAt = OffsetDateTime.now();
        String status = "SUCCESS";
        String errorMessage = null;
        O output = null;

        planningProgressService.toolStarted(tool.name(), tool.summarizeInput(input));
        try {
            output = tool.call(input);
            return output;
        } catch (RuntimeException e) {
            status = "ERROR";
            errorMessage = e.getMessage();
            throw e;
        } finally {
            OffsetDateTime endedAt = OffsetDateTime.now();
            if (state != null) {
                state.addToolExecution(ToolExecutionRecord.builder()
                        .executionId(UUID.randomUUID().toString())
                        .toolName(tool.name())
                        .status(status)
                        .inputSummary(tool.summarizeInput(input))
                        .outputSummary(output != null ? tool.summarizeOutput(output) : null)
                        .errorMessage(errorMessage)
                        .startedAt(startedAt)
                        .endedAt(endedAt)
                        .latencyMs(ChronoUnit.MILLIS.between(startedAt, endedAt))
                        .build());
            }
            planningProgressService.toolFinished(
                    tool.name(),
                    status,
                    output != null ? tool.summarizeOutput(output) : null,
                    errorMessage
            );
        }
    }
}
