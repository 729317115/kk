package com.travel.provider.mock;

import com.travel.model.Flight;
import com.travel.provider.FlightProvider;
import com.travel.provider.FlightSearchQuery;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

@Component
@ConditionalOnProperty(name = "travel.provider.flight", havingValue = "mock", matchIfMissing = true)
public class MockFlightProvider implements FlightProvider {

    @Override
    public String providerName() {
        return "mock-flight-provider";
    }

    @Override
    public List<Flight> search(FlightSearchQuery query) {
        String from = query.preferences().getDepartureCity();
        String to = query.destination().getCity();
        int pressure = query.budgetPressureLevel();
        BigDecimal base = pressure >= 2 ? BigDecimal.valueOf(1200) : pressure == 1 ? BigDecimal.valueOf(1800) : BigDecimal.valueOf(2600);
        return List.of(
                Flight.builder().airline("Tool Air").flightNo(code(from, to, "T1")).price(base).duration("3h 20m").stops(0).build(),
                Flight.builder().airline("Budget Connect").flightNo(code(from, to, "B2")).price(base.multiply(BigDecimal.valueOf(0.75))).duration("6h 10m").stops(1).build(),
                Flight.builder().airline("Comfort Airlines").flightNo(code(from, to, "C3")).price(base.multiply(BigDecimal.valueOf(1.25))).duration("3h 05m").stops(0).build()
        );
    }

    private String code(String from, String to, String suffix) {
        String seed = (from == null ? "X" : from) + (to == null ? "Y" : to) + suffix;
        return "TL" + Math.abs(seed.hashCode() % 9000 + 1000);
    }
}
