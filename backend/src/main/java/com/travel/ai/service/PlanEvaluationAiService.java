package com.travel.ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.travel.model.PlanEvaluation;
import com.travel.model.TravelPlanState;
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
public class PlanEvaluationAiService extends AbstractAiSupport {

    public PlanEvaluationAiService(ObjectProvider<ChatModel> chatModelProvider, ObjectMapper objectMapper) {
        super(chatModelProvider, objectMapper, LoggerFactory.getLogger(PlanEvaluationAiService.class));
    }

    public Optional<PlanEvaluation> evaluate(TravelPlanState state) {
        Optional<ChatModel> chatModel = chatModel();
        if (chatModel.isEmpty() || state == null) {
            return Optional.empty();
        }

        EvaluationAssistant assistant = AiServices.create(EvaluationAssistant.class, chatModel.get());
        try {
            String raw = assistant.evaluate(toJson(state));
            PlanEvaluation evaluation = objectMapper.readValue(extractJson(raw), PlanEvaluation.class);
            return Optional.of(evaluation);
        } catch (Exception e) {
            log.warn("Plan evaluation AI failed", e);
            return Optional.empty();
        }
    }

    interface EvaluationAssistant {

        @SystemMessage("""
                You are a travel plan evaluator.
                Return only valid JSON with fields: score, summary, strengths, risks, improvementSuggestions.
                score must be an integer from 0 to 100.
                Evaluate fit to preferences, budget, feasibility, risk, and completeness.
                Keep all text concise and in Chinese.
                Do not use markdown.
                """)
        @UserMessage("""
                Travel plan state JSON:
                {{stateJson}}
                """)
        String evaluate(@V("stateJson") String stateJson);
    }
}
