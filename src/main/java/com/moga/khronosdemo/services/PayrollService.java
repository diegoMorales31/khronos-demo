package com.moga.khronosdemo.services;

import com.moga.khronosdemo.dtos.response.PayrollResponseDTO;

import java.time.LocalDate;

public interface PayrollService {

    PayrollResponseDTO find(Long establishmentId);

    PayrollResponseDTO close(Long establishmentId, LocalDate closedThrough, Long actorId);

    PayrollResponseDTO reopen(Long establishmentId, LocalDate closedThrough, String reason, Long actorId);
}
