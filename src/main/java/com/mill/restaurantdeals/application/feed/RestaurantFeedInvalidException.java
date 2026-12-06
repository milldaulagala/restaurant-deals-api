package com.mill.restaurantdeals.application.feed;

public final class RestaurantFeedInvalidException extends RuntimeException {
    public RestaurantFeedInvalidException(String message) {
        super(message);
    }

    public RestaurantFeedInvalidException(String message, Throwable cause) {
        super(message, cause);
    }
}
