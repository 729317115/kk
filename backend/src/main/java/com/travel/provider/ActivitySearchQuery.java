package com.travel.provider;

import com.travel.model.Destination;
import com.travel.model.UserPreferences;

public record ActivitySearchQuery(
        UserPreferences preferences,
        Destination destination,
        int budgetPressureLevel
) {
}
