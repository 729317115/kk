package com.travel.ai.service;

import com.travel.ai.dto.ConversationExtraction;
import com.travel.model.UserPreferences;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RuleBasedConversationExtractorTest {

    @Test
    void shouldExtractCoreFieldsFromChineseTravelRequest() {
        ConversationExtraction extraction = RuleBasedConversationExtractor.extract(
                "我想从北京出发，预算10000，2026年5月1日到5月5日，两个人，想轻松一点玩",
                LocalDate.of(2026, 4, 25)
        );

        assertEquals("10000", extraction.getBudget().toPlainString());
        assertEquals("北京", extraction.getDepartureCity());
        assertEquals(2, extraction.getTravelers());
        assertEquals("2026-05-01", extraction.getStartDate());
        assertEquals("2026-05-05", extraction.getEndDate());
        assertEquals("RELAXED", extraction.getStyle());
    }

    @Test
    void shouldDetectNonTravelMessagesAsCasualChat() {
        assertFalse(RuleBasedConversationExtractor.isTravelPlanningIntent("你好", null));
        assertFalse(RuleBasedConversationExtractor.isTravelPlanningIntent("今天上海天气怎么样", null));
        assertFalse(RuleBasedConversationExtractor.isTravelPlanningIntent("讲个笑话", null));
    }

    @Test
    void shouldDetectTravelPlanningIntent() {
        assertTrue(RuleBasedConversationExtractor.isTravelPlanningIntent("帮我规划北京到上海三日游", null));
        assertTrue(RuleBasedConversationExtractor.isTravelPlanningIntent("预算5000去日本", null));
    }

    @Test
    void shouldTreatPlanningFollowUpAsIntentWhenSessionHasPreferences() {
        UserPreferences existing = UserPreferences.builder()
                .budget(BigDecimal.valueOf(5000))
                .build();

        assertTrue(RuleBasedConversationExtractor.isTravelPlanningIntent("两个人", existing));
    }

    @Test
    void shouldKeepTimeQuestionAsCasualChatEvenWithTravelContext() {
        UserPreferences existing = UserPreferences.builder()
                .budget(BigDecimal.valueOf(5000))
                .build();

        assertFalse(RuleBasedConversationExtractor.isTravelPlanningIntent("几点了", existing));
    }
}


