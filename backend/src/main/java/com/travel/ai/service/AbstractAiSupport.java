package com.travel.ai.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.model.chat.ChatModel;
import org.slf4j.Logger;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Optional;

abstract class AbstractAiSupport {

    private final ObjectProvider<ChatModel> chatModelProvider;
    protected final ObjectMapper objectMapper;
    protected final Logger log;

    protected AbstractAiSupport(ObjectProvider<ChatModel> chatModelProvider, ObjectMapper objectMapper, Logger log) {
        this.chatModelProvider = chatModelProvider;
        this.objectMapper = objectMapper;
        this.log = log;
    }

    protected Optional<ChatModel> chatModel() {
        return Optional.ofNullable(chatModelProvider.getIfAvailable());
    }

    protected String toJson(Object value) throws JsonProcessingException {
        return objectMapper.writeValueAsString(value);
    }

    protected String extractJson(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("AI response is null");
        }

        String trimmed = raw.trim();
        if (trimmed.startsWith("```")) {
            int firstBrace = trimmed.indexOf('{');
            int lastBrace = trimmed.lastIndexOf('}');
            if (firstBrace >= 0 && lastBrace > firstBrace) {
                return trimmed.substring(firstBrace, lastBrace + 1);
            }
        }
        return trimmed;
    }
}
