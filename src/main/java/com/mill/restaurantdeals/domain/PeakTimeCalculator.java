package com.mill.restaurantdeals.domain;

import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

public final class PeakTimeCalculator {
    public static final int MINUTES_PER_DAY = 24 * 60;

    private PeakTimeCalculator() {
    }

    public static Optional<PeakWindow> calculate(List<AvailabilityWindow> windows) {
        int[] dealChanges = recordDealChanges(windows);
        int[] activeDealsByMinute = countActiveDeals(dealChanges);
        int peakCount = Arrays.stream(activeDealsByMinute).max().orElse(0);

        if (peakCount == 0) {
            return Optional.empty();
        }
        return Optional.of(findEarliestPeakWindow(activeDealsByMinute, peakCount));
    }

    private static int[] recordDealChanges(List<AvailabilityWindow> windows) {
        // Indices 0 to 1439 represent 00:00 through 23:59.
        // The extra slot at index 1440 records deals ending at the day boundary (24:00).
        int[] dealChanges = new int[MINUTES_PER_DAY + 1];
        for (AvailabilityWindow window : windows) {
            int start = minuteOfDay(window.start());
            int end = minuteOfDay(window.end());

            if (window.crossesMidnight()) {
                recordInterval(dealChanges, start, MINUTES_PER_DAY);
                recordInterval(dealChanges, 0, end);
            } else {
                recordInterval(dealChanges, start, end);
            }
        }
        return dealChanges;
    }

    private static void recordInterval(int[] dealChanges, int start, int end) {
        // A deal starts counting at its start minute and stops counting at its end minute.
        dealChanges[start]++;
        dealChanges[end]--;
    }

    private static int[] countActiveDeals(int[] dealChanges) {
        int[] activeDealsByMinute = new int[MINUTES_PER_DAY];
        int activeDeals = 0;
        for (int minute = 0; minute < MINUTES_PER_DAY; minute++) {
            activeDeals += dealChanges[minute];
            activeDealsByMinute[minute] = activeDeals;
        }
        return activeDealsByMinute;
    }

    private static PeakWindow findEarliestPeakWindow(int[] activeDealsByMinute, int peakCount) {
        // The minute before 00:00 is 23:59, so a peak can already be in progress at midnight.
        int previousCount = activeDealsByMinute[MINUTES_PER_DAY - 1];
        for (int minute = 0; minute < MINUTES_PER_DAY; minute++) {
            int currentCount = activeDealsByMinute[minute];
            if (currentCount == peakCount && previousCount < peakCount) {
                int end = findFirstMinuteBelowPeak(activeDealsByMinute, peakCount, minute);
                return new PeakWindow(minute, end);
            }
            previousCount = currentCount;
        }

        // If the count never rises to the peak, it stays at the peak all day.
        return new PeakWindow(0, MINUTES_PER_DAY);
    }

    private static int findFirstMinuteBelowPeak(int[] activeDealsByMinute, int peakCount, int start) {
        int minute = nextMinute(start);
        while (activeDealsByMinute[minute] == peakCount) {
            minute = nextMinute(minute);
        }
        return minute;
    }

    private static int nextMinute(int minute) {
        if (minute == MINUTES_PER_DAY - 1) {
            return 0;
        }
        return minute + 1;
    }

    private static int minuteOfDay(LocalTime time) {
        return time.getHour() * 60 + time.getMinute();
    }

    public record PeakWindow(int startMinute, int endMinute) {}
}
