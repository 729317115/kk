package com.travel.ai.service;

import com.travel.ai.dto.PreferenceEnrichment;
import com.travel.model.UserPreferences;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class PreferenceAiService extends AbstractAiSupport {

    public PreferenceAiService(ObjectProvider<ChatModel> chatModelProvider,
                               com.fasterxml.jackson.databind.ObjectMapper objectMapper) {
        super(chatModelProvider, objectMapper, LoggerFactory.getLogger(PreferenceAiService.class));
    }

    public Optional<PreferenceEnrichment> enrich(UserPreferences preferences) {
        Optional<ChatModel> chatModel = chatModel();
        if (chatModel.isEmpty() || preferences == null) {
            return Optional.empty();
        }

        PreferenceAssistant assistant = AiServices.create(PreferenceAssistant.class, chatModel.get());
        try {
            String raw = assistant.enrich(toJson(preferences));
            PreferenceEnrichment enrichment =
                    objectMapper.readValue(extractJson(raw), PreferenceEnrichment.class);
            return Optional.of(enrichment);
        } catch (Exception e) {
            log.warn("Preference AI enrichment failed, fallback to defaults", e);
            return Optional.empty();
        }
    }

    interface PreferenceAssistant {

        @SystemMessage("""
                You enrich travel preferences.
                Return only valid JSON with fields: style, interests, note.
                style must be one of RELAXED, ADVENTURE, CULTURE, LUXURY, BUDGET_FRIENDLY.
                interests must contain 3 to 5 short strings.
                If the user already provided a style, keep it unless it is missing.
                Do not use markdown.
                """)
        @UserMessage("""
                Preferences JSON:
                {{preferencesJson}}
                """)
        String enrich(@V("preferencesJson") String preferencesJson);
    }
}
