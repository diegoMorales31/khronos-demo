package com.moga.khronosdemo.dtos.response;

import java.time.LocalDate;
import java.util.List;

public record PayrollResponseDTO(
        Long establishmentId,
        // The last day whose rates can't change; null while nothing has been closed
        LocalDate closedThrough,
        // Newest first
        List<PayrollClosingChangeResponseDTO> history
) {
}
