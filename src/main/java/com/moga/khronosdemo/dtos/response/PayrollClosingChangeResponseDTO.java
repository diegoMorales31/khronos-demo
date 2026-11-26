package com.moga.khronosdemo.dtos.response;

import com.moga.khronosdemo.entities.enums.PayrollClosingAction;

import java.time.Instant;
import java.time.LocalDate;

public record PayrollClosingChangeResponseDTO(
        Long id,
        PayrollClosingAction action,
        // The closed-through day before and after the change; null when nothing was closed
        LocalDate previousClosedThrough,
        LocalDate closedThrough,
        Instant changedAt,
        // Null if the author's account has since been deleted; the name is kept
        Long changedByUserId,
        String changedByName,
        // The reason given to reopen; null when closing
        String reason
) {
}
