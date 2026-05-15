package com.travel.agent;

import com.travel.model.PlanningState;
import com.travel.model.TravelPlanState;
import com.travel.model.TravelStyle;
import com.travel.model.UserPreferences;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest
@TestPropertySource(properties = {
        "travel.ai.enabled=true"
})
@EnabledIfEnvironmentVariable(named = "OPENAI_API_KEY", matches = ".+")
class DestinationAgentLiveTest {

    @Autowired
    private DestinationAgent destinationAgent;

    @Test
    void shouldCallRealAiWhenApiKeyIsConfigured() {
        TravelPlanState state = TravelPlanState.builder()
                .preferences(UserPreferences.builder()
                        .budget(BigDecimal.valueOf(20000))
                        .style(TravelStyle.CULTURE)
                        .startDate(LocalDate.of(2026, 5, 1))
                        .endDate(LocalDate.of(2026, 5, 5))
                        .departureCity("上海")
                        .travelers(2)
                        .interests(List.of("博物馆", "美食"))
                        .build())
                .planningState(PlanningState.PREFERENCES_READY)
                .build();

        destinationAgent.run(state);

        assertEquals(PlanningState.DESTINATION_SELECTED, state.getPlanningState());
        assertNotNull(state.getSelectedDestination());
        assertNotNull(state.getSelectedDestination().getCity());
        assertNotNull(state.getSelectedDestination().getCountry());
    }
}
