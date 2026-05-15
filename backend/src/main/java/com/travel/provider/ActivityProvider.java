package com.travel.provider;

import com.travel.model.Activity;

import java.util.List;

public interface ActivityProvider {

    String providerName();

    List<Activity> search(ActivitySearchQuery query);
}
