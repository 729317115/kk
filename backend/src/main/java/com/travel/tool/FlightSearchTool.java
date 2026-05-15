package com.travel.tool;

import com.travel.model.Destination;
import com.travel.model.Flight;
import com.travel.model.UserPreferences;
import com.travel.provider.FlightProvider;
import com.travel.provider.FlightSearchQuery;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class FlightSearchTool implements TravelTool<FlightSearchTool.Input, List<Flight>> {

    private final FlightProvider flightProvider;

    public FlightSearchTool(FlightProvider flightProvider) {
        this.flightProvider = flightProvider;
    }

    @Override
    public String name() {
        return "flight-search-tool";
    }

    @Override
    public List<Flight> call(Input input) {
        return flightProvider.search(new FlightSearchQuery(
                input.preferences(),
                input.destination(),
                input.budgetPressureLevel()
        ));
    }

    @Override
    public String summarizeInput(Input input) {
        return "provider=%s from=%s to=%s pressure=%d".formatted(
                flightProvider.providerName(),
                input.preferences().getDepartureCity(),
                input.destination().getCity(),
                input.budgetPressureLevel()
        );
    }

    @Override
    public String summarizeOutput(List<Flight> output) {
        return "flightCandidates=%d".formatted(output.size());
    }

    public record Input(UserPreferences preferences, Destination destination, int budgetPressureLevel) {
    }
}
