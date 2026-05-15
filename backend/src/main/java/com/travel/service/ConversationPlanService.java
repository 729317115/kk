package com.travel.service;

import com.travel.ai.dto.ConversationExtraction;
import com.travel.ai.service.ConversationAiService;
import com.travel.model.ChatPlanRequest;
import com.travel.model.ChatPlanResponse;
import com.travel.model.ConversationRole;
import com.travel.model.PlanningState;
import com.travel.model.TravelPlanState;
import com.travel.model.TravelStyle;
import com.travel.model.UserPreferences;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

@Service
public class ConversationPlanService {

    private static final Logger log = LoggerFactory.getLogger(ConversationPlanService.class);

    private final ConversationAiService conversationAiService;
    private final TravelPlanService travelPlanService;
    private final MemoryService memoryService;

    public ConversationPlanService(ConversationAiService conversationAiService,
                                   TravelPlanService travelPlanService,
                                   MemoryService memoryService) {
        this.conversationAiService = conversationAiService;
        this.travelPlanService = travelPlanService;
        this.memoryService = memoryService;
    }

    public ChatPlanResponse chat(ChatPlanRequest request) {
        String sessionId = memoryService.normalizeSessionId(request != null ? request.getSessionId() : null);
        String message = request != null ? request.getMessage() : null;
        if (message == null || message.isBlank()) {
            String reply = "你可以直接告诉我：从哪里出发、预算多少、几个人、哪几天出行。";
            memoryService.appendTurn(sessionId, ConversationRole.ASSISTANT, reply);
            return needMoreInfo(sessionId, reply, List.of("message"), memoryService.currentPreferences(sessionId));
        }

        memoryService.appendTurn(sessionId, ConversationRole.USER, message);

        UserPreferences preferences = memoryService.currentPreferences(sessionId);
        if (!conversationAiService.isTravelPlanningIntent(message, preferences)) {
            String reply = conversationAiService.chatCasually(message).orElse(null);
            if (reply == null || reply.isBlank()) {
                reply = "普通对话模型暂时不可用，请检查 travel.ai 配置、模型服务地址或网络连接。";
                memoryService.appendTurn(sessionId, ConversationRole.ASSISTANT, reply);
                return ChatPlanResponse.builder()
                        .sessionId(sessionId)
                        .status("FAILED")
                        .reply(reply)
                        .preferences(preferences)
                        .build();
            }
            memoryService.appendTurn(sessionId, ConversationRole.ASSISTANT, reply);
            return ChatPlanResponse.builder()
                    .sessionId(sessionId)
                    .status("CHAT")
                    .reply(reply)
                    .preferences(preferences)
                    .build();
        }

        ConversationExtraction extraction = conversationAiService.extract(message, preferences)
                .orElseGet(() -> ConversationExtraction.builder()
                        .missingFields(requiredMissingFields(preferences))
                        .assistantReply("我暂时没能理解这句话，可以换一种说法告诉我预算、出发城市、日期和人数吗？")
                        .build());

        merge(preferences, extraction);
        memoryService.savePreferences(sessionId, preferences);

        List<String> missingFields = requiredMissingFields(preferences);
        if (!missingFields.isEmpty()) {
            String reply = extraction.getAssistantReply();
            if (reply == null || reply.isBlank()) {
                reply = "还差一点信息：" + String.join("、", missingFields) + "。补充后我就可以开始规划。";
            }
            memoryService.appendTurn(sessionId, ConversationRole.ASSISTANT, reply);
            return needMoreInfo(sessionId, reply, missingFields, preferences);
        }

        log.info("Conversation planning starts, sessionId={} departure={} travelers={}",
                sessionId, preferences.getDepartureCity(), preferences.getTravelers());
        TravelPlanState plan = travelPlanService.plan(copy(preferences));
        memoryService.savePlan(sessionId, plan);

        if (plan.getPlanningState() == PlanningState.FAILED) {
            String reply = "我已经理解你的需求了，但规划过程中失败了：" + plan.getErrorMessage();
            memoryService.appendTurn(sessionId, ConversationRole.ASSISTANT, reply);
            return ChatPlanResponse.builder()
                    .sessionId(sessionId)
                    .status("FAILED")
                    .reply(reply)
                    .preferences(plan.getPreferences())
                    .plan(plan)
                    .build();
        }

        String reply = "信息够了，我已经为你生成了一版旅行计划。";
        memoryService.appendTurn(sessionId, ConversationRole.ASSISTANT, reply);
        return ChatPlanResponse.builder()
                .sessionId(sessionId)
                .status("PLANNED")
                .reply(reply)
                .preferences(plan.getPreferences())
                .plan(plan)
                .build();
    }

    public boolean isTravelPlanningIntent(ChatPlanRequest request) {
        String sessionId = memoryService.normalizeSessionId(request != null ? request.getSessionId() : null);
        String message = request != null ? request.getMessage() : null;
        if (message == null || message.isBlank()) {
            return false;
        }
        UserPreferences preferences = memoryService.currentPreferences(sessionId);
        return conversationAiService.isTravelPlanningIntent(message, preferences);
    }

    private ChatPlanResponse needMoreInfo(String sessionId, String reply, List<String> missingFields, UserPreferences preferences) {
        return ChatPlanResponse.builder()
                .sessionId(sessionId)
                .status("NEED_MORE_INFO")
                .reply(reply)
                .missingFields(new ArrayList<>(missingFields))
                .preferences(preferences)
                .build();
    }

    private void merge(UserPreferences preferences, ConversationExtraction extraction) {
        if (extraction.getBudget() != null) {
            preferences.setBudget(extraction.getBudget());
        }
        if (hasText(extraction.getDepartureCity())) {
            preferences.setDepartureCity(extraction.getDepartureCity().trim());
        }
        if (extraction.getTravelers() != null) {
            preferences.setTravelers(extraction.getTravelers());
        }
        parseDate(extraction.getStartDate()).ifPresent(preferences::setStartDate);
        parseDate(extraction.getEndDate()).ifPresent(preferences::setEndDate);
        if (hasText(extraction.getStyle())) {
            try {
                preferences.setStyle(TravelStyle.valueOf(extraction.getStyle().trim()));
            } catch (IllegalArgumentException e) {
                log.warn("Conversation AI returned unknown style {}", extraction.getStyle());
            }
        }
        if (extraction.getInterests() != null && !extraction.getInterests().isEmpty()) {
            preferences.setInterests(new ArrayList<>(extraction.getInterests()));
        }
    }

    private java.util.Optional<LocalDate> parseDate(String value) {
        if (!hasText(value)) {
            return java.util.Optional.empty();
        }
        try {
            return java.util.Optional.of(LocalDate.parse(value.trim()));
        } catch (DateTimeParseException e) {
            log.warn("Conversation AI returned invalid date {}", value);
            return java.util.Optional.empty();
        }
    }

    private List<String> requiredMissingFields(UserPreferences preferences) {
        List<String> missing = new ArrayList<>();
        if (preferences.getBudget() == null || preferences.getBudget().signum() <= 0) {
            missing.add("budget");
        }
        if (!hasText(preferences.getDepartureCity())) {
            missing.add("departureCity");
        }
        if (preferences.getStartDate() == null) {
            missing.add("startDate");
        }
        if (preferences.getEndDate() == null) {
            missing.add("endDate");
        }
        if (preferences.getTravelers() < 1) {
            missing.add("travelers");
        }
        return missing;
    }

    private UserPreferences copy(UserPreferences source) {
        if (source == null) {
            return UserPreferences.builder().build();
        }
        return UserPreferences.builder()
                .budget(source.getBudget())
                .style(source.getStyle())
                .startDate(source.getStartDate())
                .endDate(source.getEndDate())
                .departureCity(source.getDepartureCity())
                .travelers(source.getTravelers())
                .interests(source.getInterests() == null ? new ArrayList<>() : new ArrayList<>(source.getInterests()))
                .build();
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}

