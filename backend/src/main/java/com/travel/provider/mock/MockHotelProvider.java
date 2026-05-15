package com.travel.provider.mock;

import com.travel.model.Hotel;
import com.travel.provider.HotelProvider;
import com.travel.provider.HotelSearchQuery;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

@Component
@ConditionalOnProperty(name = "travel.provider.hotel", havingValue = "mock", matchIfMissing = true)
public class MockHotelProvider implements HotelProvider {

    @Override
    public String providerName() {
        return "mock-hotel-provider";
    }

    @Override
    public List<Hotel> search(HotelSearchQuery query) {
        String city = query.destination().getCity();
        int pressure = query.budgetPressureLevel();
        BigDecimal base = pressure >= 2 ? BigDecimal.valueOf(350) : pressure == 1 ? BigDecimal.valueOf(650) : BigDecimal.valueOf(950);
        return List.of(
                Hotel.builder().name(city + " Central Stay").city(city).starRating(3).pricePerNight(base).amenities(List.of("Wi-Fi", "Breakfast")).build(),
                Hotel.builder().name(city + " Culture Hotel").city(city).starRating(4).pricePerNight(base.multiply(BigDecimal.valueOf(1.35))).amenities(List.of("Local tours", "Concierge", "Breakfast")).build(),
                Hotel.builder().name(city + " Budget Inn").city(city).starRating(2).pricePerNight(base.multiply(BigDecimal.valueOf(0.7))).amenities(List.of("Wi-Fi", "Laundry")).build()
        );
    }
}
