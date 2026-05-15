package com.travel.provider.real;

import com.fasterxml.jackson.databind.JsonNode;
import com.travel.model.Activity;
import com.travel.provider.ActivityProvider;
import com.travel.provider.ActivitySearchQuery;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Component
@ConditionalOnProperty(name = "travel.provider.activity", havingValue = "real")
public class RealActivityProvider implements ActivityProvider {

    private final ProviderHttpClient providerHttpClient;
    private final RealProviderProperties properties;

    public RealActivityProvider(ProviderHttpClient providerHttpClient, RealProviderProperties properties) {
        this.providerHttpClient = providerHttpClient;
        this.properties = properties;
    }

    @Override
    public String providerName() {
        return "real-activity-provider";
    }

    @Override
    public List<Activity> search(ActivitySearchQuery query) {
        JsonNode root = providerHttpClient.call(
                properties.getActivity(),
                providerHttpClient.request(query.preferences(), query.destination(), query.budgetPressureLevel())
        );
        JsonNode activities = providerHttpClient.extractArray(root, properties.getActivity().getResultsPath(), "activities");

        List<Activity> results = new ArrayList<>();
        for (JsonNode node : activities) {
            results.add(Activity.builder()
                    .name(providerHttpClient.text(node, "name", "activityName", "title"))
                    .category(providerHttpClient.text(node, "category", "type", "theme"))
                    .price(providerHttpClient.decimal(node, BigDecimal.ZERO, "price", "cost", "amount"))
                    .duration(providerHttpClient.text(node, "duration", "durationMinutes", "timeRequired"))
                    .timeSlot(providerHttpClient.text(node, "timeSlot", "time", "recommendedTime"))
                    .build());
        }
        if (results.isEmpty()) {
            throw new IllegalStateException("Real activity provider returned no activities");
        }
        return results;
    }
}
