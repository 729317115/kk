package com.travel.service;

import com.travel.model.ChatPlanRequest;
import com.travel.model.ChatPlanResponse;
import com.travel.model.PlanningState;
import com.travel.model.PlanningTask;
import com.travel.model.PlanningTaskStatus;
import com.travel.model.TravelPlanState;
import com.travel.model.UserPreferences;
import com.travel.persistence.TravelPersistenceService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.Comparator;
import java.util.List;

@Service
public class AsyncPlanningTaskService {

    private static final Logger log = LoggerFactory.getLogger(AsyncPlanningTaskService.class);

    private final ConversationPlanService conversationPlanService;
    private final TravelPlanService travelPlanService;
    private final Executor travelPlanningExecutor;
    private final PlanningProgressService planningProgressService;
    private final TravelPersistenceService travelPersistenceService;
    private final Map<String, PlanningTask> tasks = new ConcurrentHashMap<>();

    public AsyncPlanningTaskService(ConversationPlanService conversationPlanService,
                                    TravelPlanService travelPlanService,
                                    @Qualifier("travelPlanningExecutor") Executor travelPlanningExecutor,
                                    PlanningProgressService planningProgressService,
                                    TravelPersistenceService travelPersistenceService) {
        this.conversationPlanService = conversationPlanService;
        this.travelPlanService = travelPlanService;
        this.travelPlanningExecutor = travelPlanningExecutor;
        this.planningProgressService = planningProgressService;
        this.travelPersistenceService = travelPersistenceService;
    }

    public PlanningTask submitChat(ChatPlanRequest request) {
        PlanningTask task = newTask("CHAT", summarizeChat(request));
        tasks.put(task.getTaskId(), task);
        travelPersistenceService.saveTaskToRedis(task);
        travelPersistenceService.saveTaskToMysql(task);
        planningProgressService.taskSubmitted(task.getTaskId(), task.getRequestSummary());

        CompletableFuture.runAsync(() -> runTask(task, () -> conversationPlanService.chat(request)), travelPlanningExecutor);
        return task;
    }

    public PlanningTask submitPlan(UserPreferences preferences) {
        PlanningTask task = newTask("PLAN", summarizePreferences(preferences));
        tasks.put(task.getTaskId(), task);
        travelPersistenceService.saveTaskToRedis(task);
        travelPersistenceService.saveTaskToMysql(task);
        planningProgressService.taskSubmitted(task.getTaskId(), task.getRequestSummary());

        CompletableFuture.runAsync(() -> runTask(task, () -> travelPlanService.plan(preferences)), travelPlanningExecutor);
        return task;
    }

    public Optional<PlanningTask> find(String taskId) {
        if (taskId == null || taskId.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(tasks.get(taskId.trim()));
    }

    public List<PlanningTask> listRecent() {
        return tasks.values().stream()
                .sorted(Comparator.comparing(PlanningTask::getSubmittedAt).reversed())
                .limit(20)
                .toList();
    }

    private PlanningTask newTask(String taskType, String requestSummary) {
        return PlanningTask.builder()
                .taskId(UUID.randomUUID().toString())
                .taskType(taskType)
                .status(PlanningTaskStatus.SUBMITTED)
                .requestSummary(requestSummary)
                .submittedAt(OffsetDateTime.now())
                .build();
    }

    private void runTask(PlanningTask task, TaskRunner runner) {
        TaskExecutionContext.setTaskId(task.getTaskId());
        try {
            task.setStatus(PlanningTaskStatus.RUNNING);
            task.setStartedAt(OffsetDateTime.now());
            travelPersistenceService.saveTaskToRedis(task);
            travelPersistenceService.saveTaskToMysql(task);
            planningProgressService.taskRunning(task.getTaskId(), task.getRequestSummary());
            log.info("Planning task started: taskId={} type={}", task.getTaskId(), task.getTaskType());

            Object result = runner.run();
            task.setResult(result);
            task.setStatus(isFailedResult(result) ? PlanningTaskStatus.FAILED : PlanningTaskStatus.COMPLETED);
            task.setErrorMessage(extractErrorMessage(result));
            travelPersistenceService.saveFinalPlanAndAgentRecords(task.getTaskId(), result);
        } catch (RuntimeException e) {
            task.setStatus(PlanningTaskStatus.FAILED);
            task.setErrorMessage(e.getMessage());
            log.warn("Planning task failed: taskId={}", task.getTaskId(), e);
        } finally {
            OffsetDateTime completedAt = OffsetDateTime.now();
            task.setCompletedAt(completedAt);
            task.setLatencyMs(ChronoUnit.MILLIS.between(task.getStartedAt(), completedAt));
            travelPersistenceService.saveTaskToRedis(task);
            travelPersistenceService.saveTaskToMysql(task);
            planningProgressService.taskFinished(
                    task.getTaskId(),
                    task.getStatus().name(),
                    "Task finished in %d ms".formatted(task.getLatencyMs()),
                    task.getErrorMessage()
            );
            log.info("Planning task finished: taskId={} status={} latencyMs={}",
                    task.getTaskId(), task.getStatus(), task.getLatencyMs());
            TaskExecutionContext.clear();
        }
    }

    private boolean isFailedResult(Object result) {
        if (result instanceof ChatPlanResponse response) {
            return "FAILED".equals(response.getStatus());
        }
        if (result instanceof TravelPlanState state) {
            return state.getPlanningState() == PlanningState.FAILED;
        }
        return false;
    }

    private String extractErrorMessage(Object result) {
        if (result instanceof ChatPlanResponse response && "FAILED".equals(response.getStatus())) {
            return response.getReply();
        }
        if (result instanceof TravelPlanState state && state.getPlanningState() == PlanningState.FAILED) {
            return state.getErrorMessage();
        }
        return null;
    }

    private String summarizeChat(ChatPlanRequest request) {
        if (request == null) {
            return "chatRequest=null";
        }
        String message = request.getMessage();
        if (message != null && message.length() > 80) {
            message = message.substring(0, 80) + "...";
        }
        return "sessionId=%s message=%s".formatted(request.getSessionId(), message);
    }

    private String summarizePreferences(UserPreferences preferences) {
        if (preferences == null) {
            return "preferences=null";
        }
        return "departure=%s travelers=%d budget=%s dates=%s~%s".formatted(
                preferences.getDepartureCity(),
                preferences.getTravelers(),
                preferences.getBudget(),
                preferences.getStartDate(),
                preferences.getEndDate()
        );
    }

    @FunctionalInterface
    private interface TaskRunner {
        Object run();
    }
}
