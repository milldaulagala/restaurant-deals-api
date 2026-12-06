package com.mill.restaurantdeals.application.feed;

import com.mill.restaurantdeals.domain.Restaurant;

import java.util.List;

public interface RestaurantFeed {
    List<Restaurant> fetchRestaurants();
}
