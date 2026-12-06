package com.mill.restaurantdeals.domain;

import java.util.List;

public record Restaurant(
        String objectId,
        String name,
        String address1,
        String suburb,
        String open,
        String close,
        List<Deal> deals) {

    public Restaurant {
        deals = List.copyOf(deals);
    }
}
