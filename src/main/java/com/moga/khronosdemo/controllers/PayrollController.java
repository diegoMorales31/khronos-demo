package com.moga.khronosdemo.controllers;

import com.moga.khronosdemo.dtos.request.PayrollCloseRequestDTO;
import com.moga.khronosdemo.dtos.request.PayrollReopenRequestDTO;
import com.moga.khronosdemo.dtos.response.PayrollResponseDTO;
import com.moga.khronosdemo.security.SecurityUser;
import com.moga.khronosdemo.services.PayrollService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * An establishment's payroll closing: the day up to which its workers' rates are frozen, and its history.
 * Only the establishment's owner or an admin.
 */
@RestController
@RequestMapping("/api/establishments/{establishmentId}/payroll")
public class PayrollController {

    private final PayrollService payrollService;

    public PayrollController(PayrollService payrollService) {
        this.payrollService = payrollService;
    }

    @GetMapping
    @PreAuthorize("hasRole('PLATFORM_ADMIN') or @access.ownsEstablishment(#establishmentId)")
    public PayrollResponseDTO find(@PathVariable Long establishmentId) {
        return payrollService.find(establishmentId);
    }

    @PutMapping("/close")
    @PreAuthorize("hasRole('PLATFORM_ADMIN') or @access.ownsEstablishment(#establishmentId)")
    public PayrollResponseDTO close(@PathVariable Long establishmentId, @Valid @RequestBody PayrollCloseRequestDTO request,
                                    @AuthenticationPrincipal SecurityUser principal) {
        return payrollService.close(establishmentId, request.closedThrough(), principal.getId());
    }

    @PutMapping("/reopen")
    @PreAuthorize("hasRole('PLATFORM_ADMIN') or @access.ownsEstablishment(#establishmentId)")
    public PayrollResponseDTO reopen(@PathVariable Long establishmentId, @Valid @RequestBody PayrollReopenRequestDTO request,
                                     @AuthenticationPrincipal SecurityUser principal) {
        return payrollService.reopen(establishmentId, request.closedThrough(), request.reason(), principal.getId());
    }
}
