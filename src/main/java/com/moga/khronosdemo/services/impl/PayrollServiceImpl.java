package com.moga.khronosdemo.services.impl;

import com.moga.khronosdemo.dtos.response.ErrorCode;
import com.moga.khronosdemo.dtos.response.PayrollClosingChangeResponseDTO;
import com.moga.khronosdemo.dtos.response.PayrollResponseDTO;
import com.moga.khronosdemo.entities.Establishment;
import com.moga.khronosdemo.entities.PayrollClosingChange;
import com.moga.khronosdemo.entities.User;
import com.moga.khronosdemo.entities.enums.PayrollClosingAction;
import com.moga.khronosdemo.exceptions.BusinessRuleException;
import com.moga.khronosdemo.exceptions.ResourceNotFoundException;
import com.moga.khronosdemo.repositories.EstablishmentRepository;
import com.moga.khronosdemo.repositories.PayrollClosingChangeRepository;
import com.moga.khronosdemo.repositories.UserRepository;
import com.moga.khronosdemo.services.PayrollService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Map;

/**
 * Closing an establishment's payroll up to a day, once that pay period has been paid. Costs are worked out
 * from the rates on every read, so freezing the rates of the closed days keeps their staff cost as it was
 * paid: WorkerRateServiceImpl refuses any rate that would start, change or be deleted on or before that
 * day. Closing only moves the day forward; reopening moves it back, or clears it, and needs a reason. Both
 * leave a row in the history. Both lock the establishment's row, as rate changes do, so a rate change sent
 * at the same time either lands before the close, or waits and then sees it.
 */
@Service
@Transactional
public class PayrollServiceImpl implements PayrollService {

    private final EstablishmentRepository establishmentRepository;
    private final PayrollClosingChangeRepository payrollClosingChangeRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    public PayrollServiceImpl(EstablishmentRepository establishmentRepository,
                              PayrollClosingChangeRepository payrollClosingChangeRepository,
                              UserRepository userRepository, Clock clock) {
        this.establishmentRepository = establishmentRepository;
        this.payrollClosingChangeRepository = payrollClosingChangeRepository;
        this.userRepository = userRepository;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public PayrollResponseDTO find(Long establishmentId) {
        Establishment establishment = establishmentRepository.findById(establishmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Establishment", establishmentId));
        return response(establishment);
    }

    // Up to a later day than the one it is closed through, and not after today in the establishment's zone
    @Override
    public PayrollResponseDTO close(Long establishmentId, LocalDate closedThrough, Long actorId) {
        Establishment establishment = lock(establishmentId);
        LocalDate previous = establishment.getPayrollClosedThrough();
        if (previous != null && !closedThrough.isAfter(previous)) {
            throw closedThrough(previous, "The payroll is already closed through " + previous);
        }
        if (closedThrough.isAfter(LocalDate.ofInstant(clock.instant(), establishment.getZoneId()))) {
            throw new BusinessRuleException("The payroll cannot be closed through a future day", ErrorCode.FUTURE_DATE);
        }
        establishment.setPayrollClosedThrough(closedThrough);
        return record(establishment, PayrollClosingAction.CLOSED, previous, null, actorId);
    }

    // Back to an earlier day than the one it is closed through, or null to reopen it all
    @Override
    public PayrollResponseDTO reopen(Long establishmentId, LocalDate closedThrough, String reason, Long actorId) {
        Establishment establishment = lock(establishmentId);
        LocalDate previous = establishment.getPayrollClosedThrough();
        if (previous == null || closedThrough != null && !closedThrough.isBefore(previous)) {
            throw new BusinessRuleException(previous == null
                    ? "The payroll is not closed"
                    : "The payroll is closed through " + previous + "; reopen it to an earlier day",
                    ErrorCode.PAYROLL_NOT_CLOSED);
        }
        establishment.setPayrollClosedThrough(closedThrough);
        return record(establishment, PayrollClosingAction.REOPENED, previous, reason.strip(), actorId);
    }

    /**
     * Refuses a rate change that would reprice a closed day: 409 PAYROLL_CLOSED with details.closedThrough.
     * The caller holds the establishment's lock.
     *
     * @param day the earliest day the change touches
     */
    static void checkRateChange(Establishment establishment, LocalDate day) {
        if (establishment.isPayrollClosedOn(day)) {
            LocalDate closed = establishment.getPayrollClosedThrough();
            throw closedThrough(closed, "The payroll is closed through " + closed
                    + "; a rate can't start, change or be deleted on or before that day. Add a new rate from a later day instead");
        }
    }

    private static BusinessRuleException closedThrough(LocalDate day, String message) {
        return new BusinessRuleException(message, ErrorCode.PAYROLL_CLOSED, Map.of("closedThrough", day.toString()));
    }

    private Establishment lock(Long establishmentId) {
        return establishmentRepository.lockById(establishmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Establishment", establishmentId));
    }

    private PayrollResponseDTO record(Establishment establishment, PayrollClosingAction action, LocalDate previous,
                                      String reason, Long actorId) {
        User author = userRepository.findById(actorId)
                .orElseThrow(() -> new ResourceNotFoundException("User", actorId));
        payrollClosingChangeRepository.save(new PayrollClosingChange(establishment, action, previous,
                clock.instant().truncatedTo(ChronoUnit.MICROS), author, reason));
        return response(establishment);
    }

    private PayrollResponseDTO response(Establishment establishment) {
        return new PayrollResponseDTO(establishment.getId(), establishment.getPayrollClosedThrough(),
                payrollClosingChangeRepository.findByEstablishment_IdOrderByChangedAtDescIdDesc(establishment.getId())
                        .stream()
                        .map(change -> new PayrollClosingChangeResponseDTO(change.getId(), change.getAction(),
                                change.getPreviousClosedThrough(), change.getClosedThrough(), change.getChangedAt(),
                                change.getChangedBy() != null ? change.getChangedBy().getId() : null,
                                change.getChangedByName(), change.getReason()))
                        .toList());
    }
}
