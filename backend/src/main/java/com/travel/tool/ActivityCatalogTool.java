package com.travel.tool;

import com.travel.model.Activity;
import com.travel.model.Destination;
import com.travel.model.UserPreferences;
import com.travel.provider.ActivityProvider;
import com.travel.provider.ActivitySearchQuery;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class ActivityCatalogTool implements TravelTool<ActivityCatalogTool.Input, List<Activity>> {

    private final ActivityProvider activityProvider;

    public ActivityCatalogTool(ActivityProvider activityProvider) {
        this.activityProvider = activityProvider;
    }

    @Override
    public String name() {
        return "activity-catalog-tool";
    }

    @Override
    public List<Activity> call(Input input) {
        return activityProvider.search(new ActivitySearchQuery(
                input.preferences(),
                input.destination(),
                input.budgetPressureLevel()
        ));
    }

    @Override
    public String summarizeInput(Input input) {
        return "provider=%s city=%s interests=%s pressure=%d".formatted(
                activityProvider.providerName(),
                input.destination().getCity(),
                input.preferences().getInterests(),
                input.budgetPressureLevel()
        );
    }

    @Override
    public String summarizeOutput(List<Activity> output) {
        return "activityCandidates=%d".formatted(output.size());
    }

    public record Input(UserPreferences preferences, Destination destination, int budgetPressureLevel) {
    }
}
