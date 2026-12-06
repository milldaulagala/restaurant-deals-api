package com.mill.restaurantdeals.domain;

public record Deal(
        String objectId,
        String discount,
        String dineIn,
        String lightning,
        String qtyLeft,
        String open,
        String close) {}
