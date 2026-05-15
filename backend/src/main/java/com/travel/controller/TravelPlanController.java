package com.travel.controller;

import com.travel.model.PlanningState;
import com.travel.model.ChatPlanRequest;
import com.travel.model.ChatPlanResponse;
import com.travel.model.ConversationMemory;
import com.travel.model.PlanningProgressEvent;
import com.travel.model.PlanningTask;
import com.travel.model.TravelPlanState;
import com.travel.model.UserPreferences;
import com.travel.service.AiPingService;
import com.travel.service.AsyncPlanningTaskService;
import com.travel.service.ConversationPlanService;
import com.travel.service.MemoryService;
import com.travel.service.PlanningProgressService;
import com.travel.service.TravelPlanService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.List;

/**
 * REST 控制器：健康检查 + 规划接口。
 * <p>
 * {@code POST /api/plan} 入参为 {@link UserPreferences} JSON；
 * 校验失败时流水线将 {@link TravelPlanState#getPlanningState()} 置为 {@link PlanningState#FAILED}，
 * 此处返回 400 更符合 HTTP 语义。
 * </p>
 */
@RestController
@RequestMapping("/api")
public class TravelPlanController {

    private static final String JSON_UTF8 = "application/json;charset=UTF-8";

    private final TravelPlanService travelPlanService;
    private final AiPingService aiPingService;
    private final ConversationPlanService conversationPlanService;
    private final AsyncPlanningTaskService asyncPlanningTaskService;
    private final MemoryService memoryService;
    private final PlanningProgressService planningProgressService;

    public TravelPlanController(TravelPlanService travelPlanService,
                                AiPingService aiPingService,
                                ConversationPlanService conversationPlanService,
                                AsyncPlanningTaskService asyncPlanningTaskService,
                                MemoryService memoryService,
                                PlanningProgressService planningProgressService) {
        this.travelPlanService = travelPlanService;
        this.aiPingService = aiPingService;
        this.conversationPlanService = conversationPlanService;
        this.asyncPlanningTaskService = asyncPlanningTaskService;
        this.memoryService = memoryService;
        this.planningProgressService = planningProgressService;
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "UP", "service", "travel-planner");
    }

    @GetMapping("/ai/ping")
    public ResponseEntity<Map<String, Object>> aiPing() {
        Map<String, Object> result = aiPingService.ping();
        boolean ok = Boolean.TRUE.equals(result.get("ok"));
        return ResponseEntity.status(ok ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE).body(result);
    }

    @PostMapping("/plan")
    public ResponseEntity<TravelPlanState> plan(@RequestBody UserPreferences preferences) {
        TravelPlanState state = travelPlanService.plan(preferences);
        if (state.getPlanningState() == PlanningState.FAILED) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(state);
        }
        return ResponseEntity.ok(state);
    }

    @PostMapping("/plan/async")
    public ResponseEntity<PlanningTask> planAsync(@RequestBody UserPreferences preferences) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(asyncPlanningTaskService.submitPlan(preferences));
    }

    @PostMapping("/chat")
    public ResponseEntity<ChatPlanResponse> chat(@RequestBody ChatPlanRequest request) {
        ChatPlanResponse response = conversationPlanService.chat(request);
        if ("FAILED".equals(response.getStatus())) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
        }
        return ResponseEntity.ok(response);
    }

    @PostMapping(value = "/chat/async", produces = JSON_UTF8)
    public ResponseEntity<?> chatAsync(@RequestBody ChatPlanRequest request) {
        if (!conversationPlanService.isTravelPlanningIntent(request)) {
            return ResponseEntity.ok(conversationPlanService.chat(request));
        }
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(asyncPlanningTaskService.submitChat(request));
    }

    @PostMapping(value = "/chat", consumes = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<ChatPlanResponse> chatText(@RequestBody byte[] body,
                                                     @RequestHeader(value = "X-Session-Id", required = false) String sessionId) {
        String message = decodeUtf8Text(body);
        ChatPlanResponse response = conversationPlanService.chat(new ChatPlanRequest(sessionId, message));
        if ("FAILED".equals(response.getStatus())) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
        }
        return ResponseEntity.ok(response);
    }

    @PostMapping(value = "/chat/async", consumes = MediaType.TEXT_PLAIN_VALUE, produces = JSON_UTF8)
    public ResponseEntity<?> chatTextAsync(@RequestBody byte[] body,
                                           @RequestHeader(value = "X-Session-Id", required = false) String sessionId) {
        String message = decodeUtf8Text(body);
        ChatPlanRequest request = new ChatPlanRequest(sessionId, message);
        if (!conversationPlanService.isTravelPlanningIntent(request)) {
            return ResponseEntity.ok(conversationPlanService.chat(request));
        }
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(asyncPlanningTaskService.submitChat(request));
    }

    private String decodeUtf8Text(byte[] body) {
        if (body == null || body.length == 0) {
            return "";
        }
        return new String(body, StandardCharsets.UTF_8);
    }

    @GetMapping(value = "/tasks/{taskId}", produces = JSON_UTF8)
    public ResponseEntity<PlanningTask> task(@PathVariable String taskId) {
        return asyncPlanningTaskService.find(taskId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND).build());
    }

    @GetMapping("/tasks")
    public List<PlanningTask> tasks() {
        return asyncPlanningTaskService.listRecent();
    }

    @GetMapping(value = "/tasks/{taskId}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter taskEvents(@PathVariable String taskId) {
        return planningProgressService.subscribe(taskId);
    }

    @GetMapping("/tasks/{taskId}/events/history")
    public List<PlanningProgressEvent> taskEventHistory(@PathVariable String taskId) {
        return planningProgressService.history(taskId);
    }

    @GetMapping("/memory/{sessionId}")
    public ResponseEntity<ConversationMemory> memory(@PathVariable String sessionId) {
        return memoryService.find(sessionId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND).build());
    }

    @GetMapping("/memory")
    public List<ConversationMemory> memories() {
        return memoryService.listRecent();
    }

    @DeleteMapping("/memory/{sessionId}")
    public ResponseEntity<Void> deleteMemory(@PathVariable String sessionId) {
        return memoryService.delete(sessionId)
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }
}
