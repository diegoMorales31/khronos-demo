package com.moga.khronosdemo.services.impl;

import com.moga.khronosdemo.dtos.request.ZoneRequestDTO;
import com.moga.khronosdemo.dtos.response.ZoneResponseDTO;
import com.moga.khronosdemo.entities.Establishment;
import com.moga.khronosdemo.entities.WorkerShift;
import com.moga.khronosdemo.entities.Zone;
import com.moga.khronosdemo.exceptions.BusinessRuleException;
import com.moga.khronosdemo.exceptions.ResourceNotFoundException;
import com.moga.khronosdemo.mappers.ZoneMapper;
import com.moga.khronosdemo.notifications.EventDetails;
import com.moga.khronosdemo.notifications.EventUnassignedNotification;
import com.moga.khronosdemo.notifications.Recipient;
import com.moga.khronosdemo.notifications.ShiftCancelledNotification;
import com.moga.khronosdemo.notifications.ShiftDetails;
import com.moga.khronosdemo.repositories.EstablishmentRepository;
import com.moga.khronosdemo.repositories.ZoneRepository;
import com.moga.khronosdemo.services.ZoneService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class ZoneServiceImpl implements ZoneService {

    private final ZoneRepository zoneRepository;
    private final EstablishmentRepository establishmentRepository;
    private final ZoneMapper zoneMapper;
    private final ApplicationEventPublisher eventPublisher;
    private final EventAssignmentReconciler assignmentReconciler;

    public ZoneServiceImpl(ZoneRepository zoneRepository, EstablishmentRepository establishmentRepository,
                           ZoneMapper zoneMapper, ApplicationEventPublisher eventPublisher,
                           EventAssignmentReconciler assignmentReconciler) {
        this.zoneRepository = zoneRepository;
        this.establishmentRepository = establishmentRepository;
        this.zoneMapper = zoneMapper;
        this.eventPublisher = eventPublisher;
        this.assignmentReconciler = assignmentReconciler;
    }

    @Override
    public ZoneResponseDTO create(ZoneRequestDTO request) {

        Establishment establishment = establishmentRepository.findById(request.establishmentId())
                .orElseThrow(() -> new ResourceNotFoundException("Establishment", request.establishmentId()));

        if (zoneRepository.existsByNameAndEstablishment_Id(request.name(), request.establishmentId())) {
            throw new BusinessRuleException("A zone with that name already exists in this establishment");
        }

        Zone zone = zoneMapper.toEntity(request, establishment);
        return zoneMapper.toResponse(zoneRepository.save(zone));

    }

    @Override
    @Transactional(readOnly = true)
    public ZoneResponseDTO findById(Long id) {
        return zoneMapper.toResponse(getZone(id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ZoneResponseDTO> findAll() {
        return zoneRepository.findAll().stream().map(zoneMapper::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ZoneResponseDTO> findByEstablishment(Long establishmentId) {
        return zoneRepository.findByEstablishment_Id(establishmentId).stream().map(zoneMapper::toResponse).toList();
    }

    @Override
    public ZoneResponseDTO update(Long id, ZoneRequestDTO request) {

        Zone zone = getZone(id);
        Establishment establishment = zone.getEstablishment();

        if (!establishment.getId().equals(request.establishmentId())) {
            throw new BusinessRuleException("A zone cannot be moved to another establishment");
        }
        if (zoneRepository.existsByNameAndEstablishment_IdAndIdNot(request.name(), request.establishmentId(), id)) {
            throw new BusinessRuleException("A zone with that name already exists in this establishment");
        }

        zoneMapper.updateEntity(zone, request, establishment);
        return zoneMapper.toResponse(zone);

    }

    @Override
    public void delete(Long id) {
        Zone zone = getZone(id);

        List<WorkerShift> shifts = List.copyOf(zone.getWorkerShifts());
        List<ShiftDetails> shiftDetails = shifts.stream().map(ShiftDetails::of).toList();
        for (int i = 0; i < shifts.size(); i++) {
            eventPublisher.publishEvent(
                    new ShiftCancelledNotification(Recipient.of(shifts.get(i).getWorker()), shiftDetails.get(i)));
        }

        zone.getEvents().forEach(event -> {
            EventDetails details = EventDetails.of(event);
            event.getWorkerEvents().forEach(workerEvent -> eventPublisher.publishEvent(
                    new EventUnassignedNotification(Recipient.of(workerEvent.getWorker()), details,
                            EventUnassignedNotification.EVENT_CANCELLED)));
        });

        zoneRepository.delete(zone);

        // The zone's shifts may have been what covered their workers' global events, which stay
        for (int i = 0; i < shifts.size(); i++) {
            assignmentReconciler.unassignUncoveredEvents(shifts.get(i).getWorker(), shiftDetails.get(i), null);
        }
    }

    private Zone getZone(Long id) {
        return zoneRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Zone", id));
    }
}
