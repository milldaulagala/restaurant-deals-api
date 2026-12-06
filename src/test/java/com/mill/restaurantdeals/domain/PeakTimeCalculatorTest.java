package com.mill.restaurantdeals.domain;

import com.mill.restaurantdeals.domain.PeakTimeCalculator.PeakWindow;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PeakTimeCalculatorTest {
    @Test
    void findsTheIntervalWithTheMostOverlappingWindows() {
        assertThat(PeakTimeCalculator.calculate(List.of(
                window("15:00", "19:00"), window("17:00", "21:00"), window("18:00", "20:00"))))
                .contains(peak("18:00", "19:00"));
    }

    @Test
    void choosesTheEarlierWindowWhenSeparatePeaksTie() {
        assertThat(PeakTimeCalculator.calculate(List.of(
                window("17:00", "20:00"), window("09:00", "10:00"))))
                .contains(peak("09:00", "10:00"));
    }

    @Test
    void joinsAdjacentPeakIntervalsWhenDifferentDealsKeepTheSameCount() {
        assertThat(PeakTimeCalculator.calculate(List.of(
                window("09:00", "10:00"), window("10:00", "12:00"))))
                .contains(peak("09:00", "12:00"));
    }

    @Test
    void joinsThePeakAcrossMidnight() {
        assertThat(PeakTimeCalculator.calculate(List.of(
                window("22:00", "02:00"), window("23:30", "01:00"))))
                .contains(peak("23:30", "01:00"));
    }

    @Test
    void usesActualStartTimeForATieWithAnOvernightPeak() {
        assertThat(PeakTimeCalculator.calculate(List.of(
                window("23:00", "01:00"), window("09:00", "10:00"))))
                .contains(peak("09:00", "10:00"));
    }

    @Test
    void handlesAConstantPeakAcrossTheWholeDay() {
        assertThat(PeakTimeCalculator.calculate(List.of(
                window("00:00", "12:00"), window("12:00", "00:00"))))
                .contains(new PeakWindow(0, PeakTimeCalculator.MINUTES_PER_DAY));
    }

    @Test
    void returnsNoPeakForAnEmptyWindow() {
        assertThat(PeakTimeCalculator.calculate(List.of(window("10:00", "10:00")))).isEmpty();
    }

    private static AvailabilityWindow window(String start, String end) {
        return new AvailabilityWindow(LocalTime.parse(start), LocalTime.parse(end));
    }

    private static PeakWindow peak(String start, String end) {
        return new PeakWindow(minutes(start), minutes(end));
    }

    private static int minutes(String time) {
        return LocalTime.parse(time).toSecondOfDay() / 60;
    }
}
