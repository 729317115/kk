package com.travel.service;

import com.travel.model.PlanningProgressEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Service
public class PlanningProgressService {

    private static final Logger log = LoggerFactory.getLogger(PlanningProgressService.class);
    private static final long SSE_TIMEOUT_MS = 30 * 60 * 1000L;
    private static final int MAX_HISTORY_PER_TASK = 300;

    private final Map<String, CopyOnWriteArrayList<SseEmitter>> emitters = new ConcurrentHashMap<>();
    private final Map<String, CopyOnWriteArrayList<PlanningProgressEvent>> histories = new ConcurrentHashMap<>();
    private final com.travel.persistence.TravelPersistenceService travelPersistenceService;

    public PlanningProgressService(com.travel.persistence.TravelPersistenceService travelPersistenceService) {
        this.travelPersistenceService = travelPersistenceService;
    }

    public SseEmitter subscribe(String taskId) {
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        emitters.computeIfAbsent(taskId, ignored -> new CopyOnWriteArrayList<>()).add(emitter);

        emitter.onCompletion(() -> removeEmitter(taskId, emitter));
        emitter.onTimeout(() -> removeEmitter(taskId, emitter));
        emitter.onError(error -> removeEmitter(taskId, emitter));

        send(emitter, event(taskId, "SSE", "connection", "CONNECTED", "SSE connected", null));
        for (PlanningProgressEvent event : history(taskId)) {
            send(emitter, event);
        }
        return emitter;
    }

    public List<PlanningProgressEvent> history(String taskId) {
        return new ArrayList<>(histories.getOrDefault(taskId, new CopyOnWriteArrayList<>()));
    }

    public void taskSubmitted(String taskId, String summary) {
        emit(event(taskId, "TASK", "planning-task", "SUBMITTED", summary, null));
    }

    public void taskRunning(String taskId, String summary) {
        emit(event(taskId, "TASK", "planning-task", "RUNNING", summary, null));
    }

    public void taskFinished(String taskId, String status, String summary, String errorMessage) {
        emit(event(taskId, "TASK", "planning-task", status, summary, errorMessage));
        complete(taskId);
    }

    public void agentStarted(String agentName, String summary) {
        TaskExecutionContext.currentTaskId()
                .ifPresent(taskId -> emit(event(taskId, "AGENT", agentName, "STARTED", summary, null)));
    }

    public void agentFinished(String agentName, String status, String summary, String errorMessage) {
        TaskExecutionContext.currentTaskId()
                .ifPresent(taskId -> emit(event(taskId, "AGENT", agentName, status, summary, errorMessage)));
    }

    public void toolStarted(String toolName, String summary) {
        TaskExecutionContext.currentTaskId()
                .ifPresent(taskId -> emit(event(taskId, "TOOL", toolName, "STARTED", summary, null)));
    }

    public void toolFinished(String toolName, String status, String summary, String errorMessage) {
        TaskExecutionContext.currentTaskId()
                .ifPresent(taskId -> emit(event(taskId, "TOOL", toolName, status, summary, errorMessage)));
    }

    private void emit(PlanningProgressEvent event) {
        CopyOnWriteArrayList<PlanningProgressEvent> history =
                histories.computeIfAbsent(event.getTaskId(), ignored -> new CopyOnWriteArrayList<>());
        history.add(event);
        travelPersistenceService.saveProgressEvent(event);
        while (history.size() > MAX_HISTORY_PER_TASK) {
            history.removeFirst();
        }

        for (SseEmitter emitter : emitters.getOrDefault(event.getTaskId(), new CopyOnWriteArrayList<>())) {
            send(emitter, event);
        }
    }

    private PlanningProgressEvent event(String taskId,
                                        String type,
                                        String name,
                                        String status,
                                        String summary,
                                        String errorMessage) {
        return PlanningProgressEvent.builder()
                .eventId(UUID.randomUUID().toString())
                .taskId(taskId)
                .type(type)
                .name(name)
                .status(status)
                .summary(summary)
                .errorMessage(errorMessage)
                .occurredAt(OffsetDateTime.now())
                .build();
    }

    private void send(SseEmitter emitter, PlanningProgressEvent event) {
        try {
            emitter.send(SseEmitter.event()
                    .id(event.getEventId())
                    .name(event.getType().toLowerCase())
                    .data(event));
        } catch (IOException | IllegalStateException e) {
            log.debug("SSE emitter send failed", e);
            removeEmitter(event.getTaskId(), emitter);
        }
    }

    private void complete(String taskId) {
        for (SseEmitter emitter : emitters.getOrDefault(taskId, new CopyOnWriteArrayList<>())) {
            emitter.complete();
        }
        emitters.remove(taskId);
    }

    private void removeEmitter(String taskId, SseEmitter emitter) {
        List<SseEmitter> taskEmitters = emitters.get(taskId);
        if (taskEmitters != null) {
            taskEmitters.remove(emitter);
        }
    }
}
