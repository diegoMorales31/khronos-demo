package com.moga.khronosdemo.dtos.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

// The day the payroll stays closed through, before the one it is closed through now, or null to reopen it all
public record PayrollReopenRequestDTO(
        LocalDate closedThrough,
        @NotBlank @Size(min = 3, max = 255)
        String reason
) {
}
