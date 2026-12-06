package com.mill.restaurantdeals.infrastructure.feed.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record RestaurantFeedResponse(List<RestaurantEntry> restaurants) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RestaurantEntry(
            String objectId,
            String name,
            String address1,
            String suburb,
            String open,
            String close,
            List<DealEntry> deals) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record DealEntry(
            String objectId,
            String discount,
            String dineIn,
            String lightning,
            String qtyLeft,
            @JsonAlias("start") String open,
            @JsonAlias("end") String close) {}
}
