package com.mill.restaurantdeals.infrastructure.feed;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import com.mill.restaurantdeals.application.feed.RestaurantFeed;
import com.mill.restaurantdeals.application.feed.RestaurantFeedInvalidException;
import com.mill.restaurantdeals.application.feed.RestaurantFeedUnavailableException;
import com.mill.restaurantdeals.domain.Deal;
import com.mill.restaurantdeals.domain.Restaurant;
import com.mill.restaurantdeals.infrastructure.feed.dto.RestaurantFeedResponse;
import com.mill.restaurantdeals.infrastructure.feed.dto.RestaurantFeedResponse.DealEntry;
import com.mill.restaurantdeals.infrastructure.feed.dto.RestaurantFeedResponse.RestaurantEntry;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.net.URI;
import java.util.List;

final class RestClientRestaurantFeed implements RestaurantFeed {
    private static final MediaType STRUCTURED_JSON = MediaType.parseMediaType("application/*+json");

    private final RestClient restClient;
    private final URI feedUrl;
    private final ObjectReader feedReader;

    RestClientRestaurantFeed(RestClient restClient, URI feedUrl, ObjectMapper objectMapper) {
        this.restClient = restClient;
        this.feedUrl = feedUrl;
        this.feedReader = objectMapper.readerFor(RestaurantFeedResponse.class)
                .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    }

    @Override
    public List<Restaurant> fetchRestaurants() {
        RestaurantFeedResponse response;
        try {
            response = decodeFeed(downloadFeed());
        } catch (InvalidMediaTypeException exception) {
            throw new RestaurantFeedInvalidException("Restaurant feed returned an invalid Content-Type header", exception);
        }
        if (response == null || response.restaurants() == null) {
            throw new RestaurantFeedInvalidException("Restaurant feed is missing its restaurants array");
        }

        return response.restaurants().stream()
                .map(RestClientRestaurantFeed::toRestaurant)
                .toList();
    }

    private ResponseEntity<byte[]> downloadFeed() {
        try {
            return restClient.get()
                    .uri(feedUrl)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .onStatus(status -> !status.is2xxSuccessful(), (request, upstreamResponse) -> {
                        throw new RestaurantFeedUnavailableException(
                                "Restaurant feed returned HTTP " + upstreamResponse.getStatusCode().value());
                    })
                    .toEntity(byte[].class);
        } catch (RestClientException exception) {
            throw new RestaurantFeedUnavailableException("Could not read the restaurant feed", exception);
        }
    }

    private RestaurantFeedResponse decodeFeed(ResponseEntity<byte[]> response) {
        byte[] body = response.getBody();
        if (body == null) {
            throw new RestaurantFeedInvalidException("Restaurant feed is missing its restaurants array");
        }

        MediaType contentType = response.getHeaders().getContentType();
        if (!MediaType.APPLICATION_JSON.includes(contentType) && !STRUCTURED_JSON.includes(contentType)) {
            throw new RestaurantFeedInvalidException("Restaurant feed did not return JSON");
        }

        try {
            return feedReader.readValue(body);
        } catch (IOException exception) {
            throw new RestaurantFeedInvalidException("Could not decode the restaurant feed", exception);
        }
    }

    private static Restaurant toRestaurant(RestaurantEntry entry) {
        if (entry == null || entry.deals() == null) {
            throw new RestaurantFeedInvalidException("Restaurant feed contains an invalid restaurant entry");
        }

        List<Deal> deals = entry.deals().stream()
                .map(RestClientRestaurantFeed::toDeal)
                .toList();
        return new Restaurant(
                required(entry.objectId(), "restaurant.objectId"),
                required(entry.name(), "restaurant.name"),
                required(entry.address1(), "restaurant.address1"),
                required(entry.suburb(), "restaurant.suburb"),
                required(entry.open(), "restaurant.open"),
                required(entry.close(), "restaurant.close"),
                deals);
    }

    private static Deal toDeal(DealEntry entry) {
        if (entry == null) {
            throw new RestaurantFeedInvalidException("Restaurant feed contains an invalid deal entry");
        }

        return new Deal(
                required(entry.objectId(), "deal.objectId"),
                required(entry.discount(), "deal.discount"),
                required(entry.dineIn(), "deal.dineIn"),
                required(entry.lightning(), "deal.lightning"),
                required(entry.qtyLeft(), "deal.qtyLeft"),
                entry.open(),
                entry.close());
    }

    private static String required(String value, String fieldName) {
        if (value == null) {
            throw new RestaurantFeedInvalidException("Restaurant feed is missing required field " + fieldName);
        }
        return value;
    }
}
