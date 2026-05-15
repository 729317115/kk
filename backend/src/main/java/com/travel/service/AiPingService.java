package com.travel.service;

import com.travel.config.LangChain4jProperties;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class AiPingService {

    private final ObjectProvider<ChatModel> chatModelProvider;
    private final LangChain4jProperties properties;

    public AiPingService(ObjectProvider<ChatModel> chatModelProvider, LangChain4jProperties properties) {
        this.chatModelProvider = chatModelProvider;
        this.properties = properties;
    }

    public Map<String, Object> ping() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("enabled", properties.isEnabled());
        result.put("modelName", properties.getModelName());
        result.put("baseUrl", properties.getBaseUrl());

        ChatModel chatModel = chatModelProvider.getIfAvailable();
        if (chatModel == null) {
            result.put("ok", false);
            result.put("errorType", "MODEL_NOT_CONFIGURED");
            result.put("message", "ChatModel bean is not available. Check travel.ai.enabled and api-key.");
            return result;
        }

        long start = System.currentTimeMillis();
        try {
            PingAssistant assistant = AiServices.create(PingAssistant.class, chatModel);
            String reply = assistant.ping();
            result.put("ok", true);
            result.put("latencyMs", System.currentTimeMillis() - start);
            result.put("reply", reply);
            return result;
        } catch (Exception e) {
            result.put("ok", false);
            result.put("latencyMs", System.currentTimeMillis() - start);
            result.put("errorType", e.getClass().getSimpleName());
            result.put("message", e.getMessage());
            Throwable cause = e.getCause();
            if (cause != null) {
                result.put("causeType", cause.getClass().getSimpleName());
                result.put("causeMessage", cause.getMessage());
            }
            return result;
        }
    }

    interface PingAssistant {

        @SystemMessage("You are a connectivity probe. Reply with exactly PONG.")
        @UserMessage("PING")
        String ping();
    }
}
