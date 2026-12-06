package com.mill.restaurantdeals.api.dto;

import com.mill.restaurantdeals.domain.Deal;
import com.mill.restaurantdeals.domain.Restaurant;

public record DealResponse(
        String restaurantObjectId,
        String restaurantName,
        String restaurantAddress1,
        String restaurantSuburb,
        String restaurantOpen,
        String restaurantClose,
        String dealObjectId,
        String discount,
        String dineIn,
        String lightning,
        String qtyLeft) {

    public static DealResponse from(Restaurant restaurant, Deal deal) {
        return new DealResponse(
                restaurant.objectId(), restaurant.name(), restaurant.address1(), restaurant.suburb(),
                restaurant.open(), restaurant.close(), deal.objectId(), deal.discount(),
                deal.dineIn(), deal.lightning(), deal.qtyLeft());
    }
}
