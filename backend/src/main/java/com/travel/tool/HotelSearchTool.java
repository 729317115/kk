package com.travel.tool;

import com.travel.model.Destination;
import com.travel.model.Hotel;
import com.travel.model.UserPreferences;
import com.travel.provider.HotelProvider;
import com.travel.provider.HotelSearchQuery;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class HotelSearchTool implements TravelTool<HotelSearchTool.Input, List<Hotel>> {

    private final HotelProvider hotelProvider;

    public HotelSearchTool(HotelProvider hotelProvider) {
        this.hotelProvider = hotelProvider;
    }

    @Override
    public String name() {
        return "hotel-search-tool";
    }

    @Override
    public List<Hotel> call(Input input) {
        return hotelProvider.search(new HotelSearchQuery(
                input.preferences(),
                input.destination(),
                input.budgetPressureLevel()
        ));
    }

    @Override
    public String summarizeInput(Input input) {
        return "provider=%s city=%s pressure=%d".formatted(
                hotelProvider.providerName(),
                input.destination().getCity(),
                input.budgetPressureLevel()
        );
    }

    @Override
    public String summarizeOutput(List<Hotel> output) {
        return "hotelCandidates=%d".formatted(output.size());
    }

    public record Input(UserPreferences preferences, Destination destination, int budgetPressureLevel) {
    }
}
