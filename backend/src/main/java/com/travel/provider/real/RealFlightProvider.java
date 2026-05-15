package com.travel.provider.real;

import com.fasterxml.jackson.databind.JsonNode;
import com.travel.model.Flight;
import com.travel.provider.FlightProvider;
import com.travel.provider.FlightSearchQuery;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Component
@ConditionalOnProperty(name = "travel.provider.flight", havingValue = "real")
public class RealFlightProvider implements FlightProvider {

    private final ProviderHttpClient providerHttpClient;
    private final RealProviderProperties properties;

    public RealFlightProvider(ProviderHttpClient providerHttpClient, RealProviderProperties properties) {
        this.providerHttpClient = providerHttpClient;
        this.properties = properties;
    }

    @Override
    public String providerName() {
        return "real-flight-provider";
    }

    @Override
    public List<Flight> search(FlightSearchQuery query) {
        JsonNode root = providerHttpClient.call(
                properties.getFlight(),
                providerHttpClient.request(query.preferences(), query.destination(), query.budgetPressureLevel())
        );
        JsonNode flights = providerHttpClient.extractArray(root, properties.getFlight().getResultsPath(), "flights");

        List<Flight> results = new ArrayList<>();
        for (JsonNode node : flights) {
            results.add(Flight.builder()
                    .airline(providerHttpClient.text(node, "airline", "airlineName", "carrier", "carrierName"))
                    .flightNo(providerHttpClient.text(node, "flightNo", "flightNumber", "no", "code"))
                    .price(providerHttpClient.decimal(node, BigDecimal.ZERO, "price", "fare", "amount", "totalPrice"))
                    .duration(providerHttpClient.text(node, "duration", "flightDuration", "elapsedTime"))
                    .stops(providerHttpClient.integer(node, 0, "stops", "stopCount", "transfers"))
                    .build());
        }
        if (results.isEmpty()) {
            throw new IllegalStateException("Real flight provider returned no flights");
        }
        return results;
    }
}
