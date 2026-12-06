package com.mill.restaurantdeals.domain;

import java.time.LocalTime;

public record AvailabilityWindow(LocalTime start, LocalTime end) {
    public boolean contains(LocalTime time) {
        if (crossesMidnight()) {
            return containsAcrossMidnight(time);
        }
        return containsWithinDay(time);
    }

    public boolean crossesMidnight() {
        return end.isBefore(start);
    }

    private boolean containsWithinDay(LocalTime time) {
        return !time.isBefore(start) && time.isBefore(end);
    }

    private boolean containsAcrossMidnight(LocalTime time) {
        boolean inStartDay = !time.isBefore(start);
        boolean inNextDay = time.isBefore(end);
        return inStartDay || inNextDay;
    }
}
