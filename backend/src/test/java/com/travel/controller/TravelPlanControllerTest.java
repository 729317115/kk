package com.travel.controller;

import com.travel.model.ChatPlanRequest;
import com.travel.model.ChatPlanResponse;
import com.travel.model.PlanningTask;
import com.travel.service.AiPingService;
import com.travel.service.AsyncPlanningTaskService;
import com.travel.service.ConversationPlanService;
import com.travel.service.MemoryService;
import com.travel.service.PlanningProgressService;
import com.travel.service.TravelPlanService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TravelPlanControllerTest {

    @Mock
    private TravelPlanService travelPlanService;

    @Mock
    private AiPingService aiPingService;

    @Mock
    private ConversationPlanService conversationPlanService;

    @Mock
    private AsyncPlanningTaskService asyncPlanningTaskService;

    @Mock
    private MemoryService memoryService;

    @Mock
    private PlanningProgressService planningProgressService;

    @Test
    void chatAsyncShouldReturnChatResponseWithoutSubmittingTaskForCasualMessage() {
        ChatPlanRequest request = new ChatPlanRequest("s1", "你好");
        ChatPlanResponse chatResponse = ChatPlanResponse.builder()
                .sessionId("s1")
                .status("CHAT")
                .reply("你好！")
                .build();

        when(conversationPlanService.isTravelPlanningIntent(request)).thenReturn(false);
        when(conversationPlanService.chat(request)).thenReturn(chatResponse);

        ResponseEntity<?> response = controller().chatAsync(request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(chatResponse, response.getBody());
        verify(asyncPlanningTaskService, never()).submitChat(request);
    }

    @Test
    void chatAsyncShouldSubmitTaskForTravelPlanningIntent() {
        ChatPlanRequest request = new ChatPlanRequest("s1", "帮我规划北京到上海三日游");
        PlanningTask task = PlanningTask.builder()
                .taskId("task-1")
                .taskType("CHAT")
                .build();

        when(conversationPlanService.isTravelPlanningIntent(request)).thenReturn(true);
        when(asyncPlanningTaskService.submitChat(request)).thenReturn(task);

        ResponseEntity<?> response = controller().chatAsync(request);

        assertEquals(HttpStatus.ACCEPTED, response.getStatusCode());
        assertInstanceOf(PlanningTask.class, response.getBody());
        assertEquals(task, response.getBody());
        verify(conversationPlanService, never()).chat(request);
    }

    @Test
    void chatTextAsyncShouldReturnChatResponseWithoutSubmittingTaskForCasualMessage() {
        ChatPlanRequest request = new ChatPlanRequest("s1", "你好");
        ChatPlanResponse chatResponse = ChatPlanResponse.builder()
                .sessionId("s1")
                .status("CHAT")
                .reply("你好！")
                .build();

        when(conversationPlanService.isTravelPlanningIntent(request)).thenReturn(false);
        when(conversationPlanService.chat(request)).thenReturn(chatResponse);

        ResponseEntity<?> response = controller().chatTextAsync("你好".getBytes(StandardCharsets.UTF_8), "s1");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(chatResponse, response.getBody());
        verify(asyncPlanningTaskService, never()).submitChat(request);
    }

    private TravelPlanController controller() {
        return new TravelPlanController(
                travelPlanService,
                aiPingService,
                conversationPlanService,
                asyncPlanningTaskService,
                memoryService,
                planningProgressService
        );
    }
}
