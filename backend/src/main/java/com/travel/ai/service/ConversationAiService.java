package com.travel.ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.travel.ai.dto.ConversationExtraction;
import com.travel.model.UserPreferences;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Optional;

@Service
public class ConversationAiService extends AbstractAiSupport {

    public ConversationAiService(ObjectProvider<ChatModel> chatModelProvider, ObjectMapper objectMapper) {
        super(chatModelProvider, objectMapper, LoggerFactory.getLogger(ConversationAiService.class));
    }

    public boolean isTravelPlanningIntent(String message, UserPreferences existingPreferences) {
        return RuleBasedConversationExtractor.isTravelPlanningIntent(message, existingPreferences);
    }

    public Optional<String> chatCasually(String message) {
        Optional<ChatModel> chatModel = chatModel();
        if (message == null || message.isBlank() || chatModel.isEmpty()) {
            return Optional.empty();
        }

        CasualAssistant assistant = AiServices.create(CasualAssistant.class, chatModel.get());
        try {
            return Optional.ofNullable(assistant.chat(message)).filter(reply -> !reply.isBlank());
        } catch (Exception e) {
            log.warn("Casual chat AI failed", e);
            return Optional.empty();
        }
    }

    public Optional<ConversationExtraction> extract(String message, UserPreferences existingPreferences) {
        ConversationExtraction fallback = RuleBasedConversationExtractor.extract(message, LocalDate.now());
        Optional<ChatModel> chatModel = chatModel();
        if (message == null || message.isBlank()) {
            return Optional.empty();
        }
        if (chatModel.isEmpty()) {
            return Optional.of(fallback);
        }

        ConversationAssistant assistant = AiServices.create(ConversationAssistant.class, chatModel.get());
        try {
            String raw = assistant.extract(
                    LocalDate.now().toString(),
                    message,
                    existingPreferences == null ? "{}" : toJson(existingPreferences)
            );
            log.info("Conversation AI raw response: {}", raw);
            ConversationExtraction aiResult = objectMapper.readValue(extractJson(raw), ConversationExtraction.class);
            return Optional.of(merge(aiResult, fallback));
        } catch (Exception e) {
            log.warn("Conversation AI extraction failed", e);
            return Optional.of(fallback);
        }
    }

    private ConversationExtraction merge(ConversationExtraction primary, ConversationExtraction fallback) {
        if (primary == null) {
            return fallback;
        }
        if (fallback == null) {
            return primary;
        }

        return ConversationExtraction.builder()
                .budget(primary.getBudget() != null ? primary.getBudget() : fallback.getBudget())
                .style(hasText(primary.getStyle()) ? primary.getStyle() : fallback.getStyle())
                .startDate(hasText(primary.getStartDate()) ? primary.getStartDate() : fallback.getStartDate())
                .endDate(hasText(primary.getEndDate()) ? primary.getEndDate() : fallback.getEndDate())
                .departureCity(hasText(primary.getDepartureCity()) ? primary.getDepartureCity() : fallback.getDepartureCity())
                .travelers(primary.getTravelers() != null ? primary.getTravelers() : fallback.getTravelers())
                .interests(primary.getInterests() != null && !primary.getInterests().isEmpty() ? primary.getInterests() : fallback.getInterests())
                .missingFields(primary.getMissingFields())
                .assistantReply(primary.getAssistantReply())
                .build();
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    interface ConversationAssistant {

        @SystemMessage("""
                You are a travel planning dialogue parser.
                Extract structured travel preferences from the user's natural-language message.
                Merge with existing preferences when the user is continuing a conversation.

                Return only valid JSON, no markdown.
                JSON fields:
                {
                  "budget": number or null,
                  "style": "RELAXED" | "ADVENTURE" | "CULTURE" | "LUXURY" | "BUDGET_FRIENDLY" | null,
                  "startDate": "yyyy-MM-dd" or null,
                  "endDate": "yyyy-MM-dd" or null,
                  "departureCity": string or null,
                  "travelers": integer or null,
                  "interests": string[],
                  "missingFields": string[],
                  "assistantReply": string
                }

                Required fields for planning are budget, departureCity, startDate, endDate and travelers.
                If dates are written without a year, infer the most reasonable year from currentDate.
                If style or interests are missing, do not block planning; infer them only when the message clearly implies them.
                assistantReply should be a short Chinese reply. If required fields are missing, ask for only those missing fields.
                """)
        @UserMessage("""
                currentDate:
                {{currentDate}}

                existingPreferences:
                {{existingPreferencesJson}}

                userMessage:
                {{message}}
                """)
        String extract(@V("currentDate") String currentDate,
                       @V("message") String message,
                       @V("existingPreferencesJson") String existingPreferencesJson);
    }

    interface CasualAssistant {

        @SystemMessage("""
                You are a helpful general-purpose Chinese chat assistant.
                The user is not asking for travel planning, so answer naturally like a normal GPT chat.
                Be concise, friendly and directly answer the user's question.
                Do not redirect the user back to travel planning unless they ask about travel.
                """)
        @UserMessage("{{message}}")
        String chat(@V("message") String message);
    }
}

