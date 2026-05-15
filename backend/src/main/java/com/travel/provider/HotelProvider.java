package com.travel.provider;

import com.travel.model.Hotel;

import java.util.List;

public interface HotelProvider {

    String providerName();

    List<Hotel> search(HotelSearchQuery query);
}
