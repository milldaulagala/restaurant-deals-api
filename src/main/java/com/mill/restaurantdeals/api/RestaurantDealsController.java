package com.mill.restaurantdeals.api;

import com.mill.restaurantdeals.api.dto.DealResponse;
import com.mill.restaurantdeals.api.dto.DealsResponse;
import com.mill.restaurantdeals.api.dto.PeakTimeResponse;
import com.mill.restaurantdeals.application.RestaurantDealsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.ResolverStyle;
import java.util.Locale;

@RestController
public class RestaurantDealsController {
    private static final DateTimeFormatter REQUEST_TIME_24_HOUR =
            DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT).withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter REQUEST_TIME_12_HOUR = new DateTimeFormatterBuilder()
            .parseCaseInsensitive()
            .appendPattern("h:mma")
            .toFormatter(Locale.ENGLISH)
            .withResolverStyle(ResolverStyle.STRICT);

    private final RestaurantDealsService dealsService;

    public RestaurantDealsController(RestaurantDealsService dealsService) {
        this.dealsService = dealsService;
    }

    @GetMapping("/deals")
    public DealsResponse findDeals(@RequestParam("timeOfDay") String timeOfDay) {
        LocalTime time = parseRequestTime(timeOfDay);
        return new DealsResponse(dealsService.findDealsAt(time).stream()
                .map(match -> DealResponse.from(match.restaurant(), match.deal()))
                .toList());
    }

    @GetMapping("/deals/peak")
    public PeakTimeResponse findPeakTime() {
        return dealsService.findPeakTime()
                .map(PeakTimeResponse::from)
                .orElseGet(PeakTimeResponse::empty);
    }

    private static LocalTime parseRequestTime(String timeOfDay) {
        String normalizedTime = timeOfDay.toUpperCase(Locale.ROOT);
        boolean hasAmPm = normalizedTime.endsWith("AM") || normalizedTime.endsWith("PM");
        DateTimeFormatter formatter = hasAmPm ? REQUEST_TIME_12_HOUR : REQUEST_TIME_24_HOUR;
        return LocalTime.parse(timeOfDay, formatter);
    }
}
