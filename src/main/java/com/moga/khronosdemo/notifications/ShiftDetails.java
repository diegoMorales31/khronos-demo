package com.moga.khronosdemo.notifications;

import com.moga.khronosdemo.entities.WorkerShift;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Objects;

// notes is null when the shift has none
public record ShiftDetails(LocalDate date, LocalTime startTime, LocalTime endTime, String zoneName, String notes) {

    public static ShiftDetails of(WorkerShift shift) {
        return new ShiftDetails(shift.getDate(), shift.getStartTime(), shift.getEndTime(), shift.getZone().getName(),
                shift.getNotes());
    }

    // Same day, times and zone: what decides which events the shift covers. The notes don't
    public boolean sameTimeAndPlace(ShiftDetails other) {
        return date.equals(other.date) && startTime.equals(other.startTime) && endTime.equals(other.endTime)
                && Objects.equals(zoneName, other.zoneName);
    }

    // The shift runs past midnight, as in 18:00-02:00
    public boolean endsNextDay() {
        return WorkerShift.endsNextDay(startTime, endTime);
    }

    public LocalDateTime startDateTime() {
        return date.atTime(startTime);
    }

    public LocalDateTime endDateTime() {
        return WorkerShift.endOf(date, startTime, endTime);
    }
}
