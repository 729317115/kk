package com.travel.service;

import com.travel.ai.dto.ConversationExtraction;
import com.travel.ai.service.ConversationAiService;
import com.travel.model.ChatPlanRequest;
import com.travel.model.ChatPlanResponse;
import com.travel.model.PlanningState;
import com.travel.model.TravelPlanState;
import com.travel.model.TravelStyle;
import com.travel.model.UserPreferences;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConversationPlanServiceTest {

    @Mock
    private ConversationAiService conversationAiService;

    @Mock
    private TravelPlanService travelPlanService;

    @Mock
    private MemoryService memoryService;

    @Test
    void shouldReturnCasualChatWithoutPlanningForGreeting() {
        when(memoryService.normalizeSessionId("s1")).thenReturn("s1");
        when(memoryService.currentPreferences("s1")).thenReturn(UserPreferences.builder().build());
        when(conversationAiService.isTravelPlanningIntent(eq("你好"), any())).thenReturn(false);
        when(conversationAiService.chatCasually("你好")).thenReturn(Optional.of("你好，有什么想聊的？"));

        ChatPlanResponse response = service().chat(new ChatPlanRequest("s1", "你好"));

        assertEquals("CHAT", response.getStatus());
        assertEquals("你好，有什么想聊的？", response.getReply());
        assertNull(response.getPlan());
        verify(conversationAiService, never()).extract(any(), any());
        verify(travelPlanService, never()).plan(any());
    }

    @Test
    void shouldReturnCasualChatWithoutPlanningForWeatherChat() {
        when(memoryService.normalizeSessionId("s1")).thenReturn("s1");
        when(memoryService.currentPreferences("s1")).thenReturn(UserPreferences.builder().build());
        when(conversationAiService.isTravelPlanningIntent(eq("今天上海天气怎么样"), any())).thenReturn(false);
        when(conversationAiService.chatCasually("今天上海天气怎么样")).thenReturn(Optional.of("上海今天可能有雨，出门记得看实时天气。"));

        ChatPlanResponse response = service().chat(new ChatPlanRequest("s1", "今天上海天气怎么样"));

        assertEquals("CHAT", response.getStatus());
        assertEquals("上海今天可能有雨，出门记得看实时天气。", response.getReply());
        assertNull(response.getPlan());
        verify(conversationAiService, never()).extract(any(), any());
        verify(travelPlanService, never()).plan(any());
    }

    @Test
    void shouldReturnCasualChatWithoutPlanningForJokeRequest() {
        when(memoryService.normalizeSessionId("s1")).thenReturn("s1");
        when(memoryService.currentPreferences("s1")).thenReturn(UserPreferences.builder().build());
        when(conversationAiService.isTravelPlanningIntent(eq("讲个笑话"), any())).thenReturn(false);
        when(conversationAiService.chatCasually("讲个笑话")).thenReturn(Optional.of("为什么程序员喜欢深夜写代码？因为 bug 也困了。"));

        ChatPlanResponse response = service().chat(new ChatPlanRequest("s1", "讲个笑话"));

        assertEquals("CHAT", response.getStatus());
        assertEquals("为什么程序员喜欢深夜写代码？因为 bug 也困了。", response.getReply());
        assertNull(response.getPlan());
        verify(conversationAiService, never()).extract(any(), any());
        verify(travelPlanService, never()).plan(any());
    }

    @Test
    void shouldUseGeneralChatForNonTravelTimeQuestion() {
        when(memoryService.normalizeSessionId("s1")).thenReturn("s1");
        when(memoryService.currentPreferences("s1")).thenReturn(UserPreferences.builder().build());
        when(conversationAiService.isTravelPlanningIntent(eq("几点了"), any())).thenReturn(false);
        when(conversationAiService.chatCasually("几点了")).thenReturn(Optional.of("现在是 09:30。"));

        ChatPlanResponse response = service().chat(new ChatPlanRequest("s1", "几点了"));

        assertEquals("CHAT", response.getStatus());
        assertEquals("现在是 09:30。", response.getReply());
        assertNull(response.getPlan());
        verify(conversationAiService, never()).extract(any(), any());
        verify(travelPlanService, never()).plan(any());
    }

    @Test
    void shouldFailClearlyWhenGeneralChatModelIsUnavailable() {
        when(memoryService.normalizeSessionId("s1")).thenReturn("s1");
        when(memoryService.currentPreferences("s1")).thenReturn(UserPreferences.builder().build());
        when(conversationAiService.isTravelPlanningIntent(eq("随便聊一句"), any())).thenReturn(false);
        when(conversationAiService.chatCasually("随便聊一句")).thenReturn(Optional.empty());

        ChatPlanResponse response = service().chat(new ChatPlanRequest("s1", "随便聊一句"));

        assertEquals("FAILED", response.getStatus());
        assertEquals("普通对话模型暂时不可用，请检查 travel.ai 配置、模型服务地址或网络连接。", response.getReply());
        assertNull(response.getPlan());
        verify(conversationAiService, never()).extract(any(), any());
        verify(travelPlanService, never()).plan(any());
    }

    @Test
    void shouldContinuePlanningFlowWhenIntentIsTravelPlanning() {
        UserPreferences emptyPreferences = UserPreferences.builder().build();
        UserPreferences plannedPreferences = plannedPreferences();
        TravelPlanState plan = TravelPlanState.builder()
                .planningState(PlanningState.COMPLETE)
                .preferences(plannedPreferences)
                .build();

        when(memoryService.normalizeSessionId("s1")).thenReturn("s1");
        when(memoryService.currentPreferences("s1")).thenReturn(emptyPreferences);
        when(conversationAiService.isTravelPlanningIntent(eq("帮我规划北京到上海三日游"), any())).thenReturn(true);
        when(conversationAiService.extract(eq("帮我规划北京到上海三日游"), any()))
                .thenReturn(Optional.of(ConversationExtraction.builder()
                        .budget(BigDecimal.valueOf(5000))
                        .departureCity("北京")
                        .startDate("2026-05-01")
                        .endDate("2026-05-03")
                        .travelers(2)
                        .style("CULTURE")
                        .build()));
        when(travelPlanService.plan(any())).thenReturn(plan);

        ChatPlanResponse response = service().chat(new ChatPlanRequest("s1", "帮我规划北京到上海三日游"));

        assertEquals("PLANNED", response.getStatus());
        verify(conversationAiService).extract(eq("帮我规划北京到上海三日游"), any());
        verify(travelPlanService).plan(any());
    }

    private ConversationPlanService service() {
        return new ConversationPlanService(conversationAiService, travelPlanService, memoryService);
    }

    private UserPreferences plannedPreferences() {
        return UserPreferences.builder()
                .budget(BigDecimal.valueOf(5000))
                .departureCity("北京")
                .startDate(LocalDate.of(2026, 5, 1))
                .endDate(LocalDate.of(2026, 5, 3))
                .travelers(2)
                .style(TravelStyle.CULTURE)
                .build();
    }
}
