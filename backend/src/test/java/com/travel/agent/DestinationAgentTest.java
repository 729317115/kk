package com.travel.agent;

import com.travel.ai.service.DestinationAiService;
import com.travel.model.Destination;
import com.travel.model.PlanningState;
import com.travel.model.TravelPlanState;
import com.travel.model.TravelStyle;
import com.travel.model.UserPreferences;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DestinationAgentTest {

    @Mock
    private DestinationAiService destinationAiService;

    @InjectMocks
    private DestinationAgent destinationAgent;

    @Test
    void shouldUseAiRecommendationWhenAvailable() {
        Destination aiDestination = Destination.builder()
                .city("Paris")
                .country("France")
                .description("AI recommendation")
                .highlights(List.of("Louvre", "museum"))
                .safetyScore(8.0)
                .build();

        when(destinationAiService.recommend(any())).thenReturn(Optional.of(aiDestination));

        TravelPlanState state = TravelPlanState.builder()
                .preferences(samplePreferences())
                .planningState(PlanningState.PREFERENCES_READY)
                .build();

        destinationAgent.run(state);

        assertEquals(PlanningState.DESTINATION_SELECTED, state.getPlanningState());
        assertNotNull(state.getSelectedDestination());
        assertEquals("Paris", state.getSelectedDestination().getCity());
        verify(destinationAiService).recommend(any());
    }

    @Test
    void shouldFailWhenAiIsUnavailable() {
        when(destinationAiService.recommend(any())).thenReturn(Optional.empty());

        TravelPlanState state = TravelPlanState.builder()
                .preferences(samplePreferences())
                .planningState(PlanningState.PREFERENCES_READY)
                .build();

        destinationAgent.run(state);

        assertEquals(PlanningState.FAILED, state.getPlanningState());
        assertEquals("Destination AI recommendation failed", state.getErrorMessage());
        verify(destinationAiService).recommend(any());
    }

    private UserPreferences samplePreferences() {
        return UserPreferences.builder()
                .budget(BigDecimal.valueOf(12000))
                .style(TravelStyle.CULTURE)
                .startDate(LocalDate.of(2026, 5, 1))
                .endDate(LocalDate.of(2026, 5, 5))
                .departureCity("Shanghai")
                .travelers(2)
                .interests(List.of("museum", "food"))
                .build();
    }
}
