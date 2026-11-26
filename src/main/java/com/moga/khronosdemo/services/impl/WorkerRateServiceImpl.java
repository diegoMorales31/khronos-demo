package com.moga.khronosdemo.services.impl;

import com.moga.khronosdemo.dtos.request.WorkerRateRequestDTO;
import com.moga.khronosdemo.dtos.response.WorkerRateResponseDTO;
import com.moga.khronosdemo.entities.Establishment;
import com.moga.khronosdemo.entities.Worker;
import com.moga.khronosdemo.entities.WorkerRate;
import com.moga.khronosdemo.exceptions.BusinessRuleException;
import com.moga.khronosdemo.exceptions.ResourceNotFoundException;
import com.moga.khronosdemo.mappers.WorkerRateMapper;
import com.moga.khronosdemo.repositories.EstablishmentRepository;
import com.moga.khronosdemo.repositories.WorkerRateRepository;
import com.moga.khronosdemo.repositories.WorkerRepository;
import com.moga.khronosdemo.services.WorkerRateService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
@Transactional
public class WorkerRateServiceImpl implements WorkerRateService {

    private final WorkerRateRepository workerRateRepository;
    private final WorkerRepository workerRepository;
    private final WorkerRateMapper workerRateMapper;
    private final EstablishmentRepository establishmentRepository;
    private final Clock clock;

    public WorkerRateServiceImpl(WorkerRateRepository workerRateRepository, WorkerRepository workerRepository,
                                 WorkerRateMapper workerRateMapper, EstablishmentRepository establishmentRepository,
                                 Clock clock) {
        this.workerRateRepository = workerRateRepository;
        this.workerRepository = workerRepository;
        this.workerRateMapper = workerRateMapper;
        this.establishmentRepository = establishmentRepository;
        this.clock = clock;
    }

    // Most recent first, so the rate in force today is usually at the top
    @Override
    @Transactional(readOnly = true)
    public List<WorkerRateResponseDTO> findByWorker(Long workerId) {
        getWorker(workerId);
        return workerRateRepository.findByWorker_UserIdOrderByEffectiveFromDesc(workerId).stream()
                .map(workerRateMapper::toResponse)
                .toList();
    }

    // A pay change is a new rate from a later day. The unique constraint on (worker_id, effective_from)
    // still answers 409 if two requests add the same day at once.
    @Override
    public WorkerRateResponseDTO create(Long workerId, WorkerRateRequestDTO request) {
        Worker worker = getWorker(workerId);
        PayrollServiceImpl.checkRateChange(lockEstablishment(worker), request.effectiveFrom());
        if (workerRateRepository.existsByWorker_UserIdAndEffectiveFrom(workerId, request.effectiveFrom())) {
            throw new BusinessRuleException("The worker already has a rate effective from " + request.effectiveFrom());
        }
        WorkerRate rate = workerRateMapper.toEntity(request, worker, clock.instant().truncatedTo(ChronoUnit.MICROS));
        return workerRateMapper.toResponse(workerRateRepository.save(rate));
    }

    // Fixes a wrong amount or start day. Costs are worked out from the rates on every read, so the days
    // the rate covers, before and after the edit, are repriced straight away; none of them can be a day
    // the payroll is closed on.
    @Override
    public WorkerRateResponseDTO update(Long workerId, Long rateId, WorkerRateRequestDTO request) {
        WorkerRate rate = getRate(workerId, rateId);
        // Both the days it covered and those it will cover are repriced, from the earlier start on
        LocalDate from = request.effectiveFrom().isBefore(rate.getEffectiveFrom()) ? request.effectiveFrom() : rate.getEffectiveFrom();
        PayrollServiceImpl.checkRateChange(lockEstablishment(rate.getWorker()), from);
        if (workerRateRepository.existsByWorker_UserIdAndEffectiveFromAndIdNot(workerId, request.effectiveFrom(), rateId)) {
            throw new BusinessRuleException("The worker already has a rate effective from " + request.effectiveFrom());
        }
        rate.update(request.hourlyRate().setScale(2), request.effectiveFrom());
        return workerRateMapper.toResponse(workerRateRepository.save(rate));
    }

    // Any rate can go, in force or not: the days it covered fall back to the rate before it (or have no
    // cost if it was the first). The only rate can't go, since every cost would turn unknown; it is
    // edited instead.
    @Override
    public void delete(Long workerId, Long rateId) {
        WorkerRate rate = getRate(workerId, rateId);
        PayrollServiceImpl.checkRateChange(lockEstablishment(rate.getWorker()), rate.getEffectiveFrom());
        if (workerRateRepository.countByWorker_UserId(workerId) == 1) {
            throw new BusinessRuleException("Cannot delete the worker's only rate; edit it instead");
        }
        workerRateRepository.delete(rate);
    }

    // A rate change takes the establishment's lock, as closing its payroll does, so the two take turns
    private Establishment lockEstablishment(Worker worker) {
        Long establishmentId = worker.getEstablishment().getId();
        return establishmentRepository.lockById(establishmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Establishment", establishmentId));
    }

    private WorkerRate getRate(Long workerId, Long rateId) {
        return workerRateRepository.findByIdAndWorker_UserId(rateId, workerId)
                .orElseThrow(() -> new ResourceNotFoundException("WorkerRate", rateId));
    }

    private Worker getWorker(Long id) {
        return workerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Worker", id));
    }
}
