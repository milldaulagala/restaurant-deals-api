package com.mill.restaurantdeals.application.feed;

public final class RestaurantFeedUnavailableException extends RuntimeException {
    public RestaurantFeedUnavailableException(String message) {
        super(message);
    }

    public RestaurantFeedUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
