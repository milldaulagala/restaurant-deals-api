package com.mill.restaurantdeals.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.mill.restaurantdeals.domain.PeakTimeCalculator;
import com.mill.restaurantdeals.domain.PeakTimeCalculator.PeakWindow;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record PeakTimeResponse(String peakTimeStart, String peakTimeEnd) {
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);

    public static PeakTimeResponse from(PeakWindow window) {
        return new PeakTimeResponse(format(window.startMinute()), format(window.endMinute()));
    }

    public static PeakTimeResponse empty() {
        return new PeakTimeResponse(null, null);
    }

    private static String format(int minute) {
        if (minute == PeakTimeCalculator.MINUTES_PER_DAY) {
            return "24:00";
        }
        return LocalTime.MIDNIGHT.plusMinutes(minute).format(TIME_FORMAT);
    }
}
