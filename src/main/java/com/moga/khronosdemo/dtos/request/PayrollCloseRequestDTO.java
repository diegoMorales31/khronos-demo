package com.moga.khronosdemo.dtos.request;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

// The last day the payroll closes: it must be after the day it is closed through now, and not in the future
public record PayrollCloseRequestDTO(
        @NotNull
        LocalDate closedThrough
) {
}
