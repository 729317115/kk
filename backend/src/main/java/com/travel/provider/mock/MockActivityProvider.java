package com.travel.provider.mock;

import com.travel.model.Activity;
import com.travel.provider.ActivityProvider;
import com.travel.provider.ActivitySearchQuery;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

@Component
@ConditionalOnProperty(name = "travel.provider.activity", havingValue = "mock", matchIfMissing = true)
public class MockActivityProvider implements ActivityProvider {

    @Override
    public String providerName() {
        return "mock-activity-provider";
    }

    @Override
    public List<Activity> search(ActivitySearchQuery query) {
        String city = query.destination().getCity();
        int pressure = query.budgetPressureLevel();
        BigDecimal paid = pressure >= 2 ? BigDecimal.valueOf(80) : pressure == 1 ? BigDecimal.valueOf(180) : BigDecimal.valueOf(350);
        return List.of(
                Activity.builder().name(city + " walking route").category("sightseeing").price(BigDecimal.ZERO).duration("120").timeSlot("Morning").build(),
                Activity.builder().name(city + " local food experience").category("food").price(paid).duration("90").timeSlot("Lunch").build(),
                Activity.builder().name(city + " culture museum").category("museum").price(paid.multiply(BigDecimal.valueOf(0.6))).duration("120").timeSlot("Afternoon").build(),
                Activity.builder().name(city + " evening show").category("culture").price(paid.multiply(BigDecimal.valueOf(1.4))).duration("120").timeSlot("Evening").build()
        );
    }
}
