package com.moga.khronosdemo.dtos.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalTime;

public record WorkerShiftRequestDTO(
        @NotNull
        Long workerId,

        @NotNull
        LocalDate date,

        @NotNull
        LocalTime startTime,

        @NotNull
        LocalTime endTime,

        @NotNull
        Long zoneId,

        // Optional; a blank one is saved as none
        @Size(max = 500)
        String notes
) {
}
