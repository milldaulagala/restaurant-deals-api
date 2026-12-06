package com.mill.restaurantdeals.api;

import com.mill.restaurantdeals.application.feed.RestaurantFeedInvalidException;
import com.mill.restaurantdeals.application.feed.RestaurantFeedUnavailableException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.format.DateTimeParseException;

@RestControllerAdvice
class ApiExceptionHandler {
    @ExceptionHandler({MissingServletRequestParameterException.class, DateTimeParseException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ErrorResponse invalidTime() {
        return new ErrorResponse("timeOfDay is required in HH:mm or h:mma format (for example, 15:00 or 3:00pm)");
    }

    @ExceptionHandler(RestaurantFeedUnavailableException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    ErrorResponse feedUnavailable() {
        return new ErrorResponse("Restaurant deal data is temporarily unavailable");
    }

    @ExceptionHandler(RestaurantFeedInvalidException.class)
    @ResponseStatus(HttpStatus.BAD_GATEWAY)
    FeedErrorResponse invalidFeed() {
        return new FeedErrorResponse("INVALID_UPSTREAM_FEED", "The restaurant deal feed contains invalid data.");
    }

    record ErrorResponse(String message) {}

    record FeedErrorResponse(String code, String message) {}
}
