package com.travel.provider.real;

import com.fasterxml.jackson.databind.JsonNode;
import com.travel.model.Hotel;
import com.travel.provider.HotelProvider;
import com.travel.provider.HotelSearchQuery;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Component
@ConditionalOnProperty(name = "travel.provider.hotel", havingValue = "real")
public class RealHotelProvider implements HotelProvider {

    private final ProviderHttpClient providerHttpClient;
    private final RealProviderProperties properties;

    public RealHotelProvider(ProviderHttpClient providerHttpClient, RealProviderProperties properties) {
        this.providerHttpClient = providerHttpClient;
        this.properties = properties;
    }

    @Override
    public String providerName() {
        return "real-hotel-provider";
    }

    @Override
    public List<Hotel> search(HotelSearchQuery query) {
        JsonNode root = providerHttpClient.call(
                properties.getHotel(),
                providerHttpClient.request(query.preferences(), query.destination(), query.budgetPressureLevel())
        );
        JsonNode hotels = providerHttpClient.extractArray(root, properties.getHotel().getResultsPath(), "hotels");

        List<Hotel> results = new ArrayList<>();
        for (JsonNode node : hotels) {
            results.add(Hotel.builder()
                    .name(providerHttpClient.text(node, "name", "hotelName", "title"))
                    .city(providerHttpClient.text(node, "city", "destinationCity", "location"))
                    .starRating(providerHttpClient.integer(node, 3, "starRating", "stars", "rating"))
                    .pricePerNight(providerHttpClient.decimal(node, BigDecimal.ZERO, "pricePerNight", "nightlyPrice", "price", "amount"))
                    .amenities(providerHttpClient.stringList(node, "amenities", "facilities", "tags"))
                    .build());
        }
        if (results.isEmpty()) {
            throw new IllegalStateException("Real hotel provider returned no hotels");
        }
        return results;
    }
}
