package com.travel.provider;

import com.travel.model.Flight;

import java.util.List;

public interface FlightProvider {

    String providerName();

    List<Flight> search(FlightSearchQuery query);
}
