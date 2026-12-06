package com.mill.restaurantdeals.application;

import com.mill.restaurantdeals.application.feed.RestaurantFeed;
import com.mill.restaurantdeals.application.feed.RestaurantFeedInvalidException;
import com.mill.restaurantdeals.domain.AvailabilityWindow;
import com.mill.restaurantdeals.domain.Deal;
import com.mill.restaurantdeals.domain.PeakTimeCalculator;
import com.mill.restaurantdeals.domain.PeakTimeCalculator.PeakWindow;
import com.mill.restaurantdeals.domain.Restaurant;
import org.springframework.stereotype.Service;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

@Service
public class RestaurantDealsService {
    private static final DateTimeFormatter FEED_TIME = new DateTimeFormatterBuilder()
            .parseCaseInsensitive()
            .appendPattern("h:mma")
            .toFormatter(Locale.ENGLISH)
            .withResolverStyle(ResolverStyle.STRICT);

    private final RestaurantFeed feed;

    public RestaurantDealsService(RestaurantFeed feed) {
        this.feed = feed;
    }

    public List<AvailableDeal> findDealsAt(LocalTime time) {
        return availableDeals()
                .filter(match -> match.window().contains(time))
                .toList();
    }

    public Optional<PeakWindow> findPeakTime() {
        List<AvailabilityWindow> windows = availableDeals()
                .map(AvailableDeal::window)
                .toList();
        return PeakTimeCalculator.calculate(windows);
    }

    private Stream<AvailableDeal> availableDeals() {
        return feed.fetchRestaurants().stream()
                .flatMap(restaurant -> restaurant.deals().stream()
                        .filter(RestaurantDealsService::hasRemainingQuantity)
                        .map(deal -> new AvailableDeal(restaurant, deal, availability(restaurant, deal))));
    }

    private static boolean hasRemainingQuantity(Deal deal) {
        try {
            return Integer.parseInt(deal.qtyLeft()) > 0;
        } catch (NumberFormatException exception) {
            throw new RestaurantFeedInvalidException("Restaurant feed contains an invalid deal quantity", exception);
        }
    }

    private static AvailabilityWindow availability(Restaurant restaurant, Deal deal) {
        String start = deal.open() == null ? restaurant.open() : deal.open();
        String end = deal.close() == null ? restaurant.close() : deal.close();
        return parseWindow(start, end);
    }

    private static AvailabilityWindow parseWindow(String start, String end) {
        if (start == null || end == null) {
            throw new RestaurantFeedInvalidException("Restaurant feed contains an incomplete availability window");
        }
        try {
            return new AvailabilityWindow(
                    LocalTime.parse(start.strip(), FEED_TIME),
                    LocalTime.parse(end.strip(), FEED_TIME));
        } catch (DateTimeParseException exception) {
            throw new RestaurantFeedInvalidException("Restaurant feed contains an invalid availability window", exception);
        }
    }

    public record AvailableDeal(Restaurant restaurant, Deal deal, AvailabilityWindow window) {}
}
