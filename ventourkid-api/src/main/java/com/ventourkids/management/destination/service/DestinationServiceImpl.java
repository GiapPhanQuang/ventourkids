package com.ventourkids.management.destination.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.management.destination.dto.CreateDestinationRequest;
import com.ventourkids.management.destination.dto.DestinationResponse;
import com.ventourkids.management.destination.dto.UpdateDestinationRequest;
import com.ventourkids.management.destination.entity.Destination;
import com.ventourkids.management.destination.entity.DestinationStatus;
import com.ventourkids.management.destination.event.DestinationCreatedEvent;
import com.ventourkids.management.destination.event.DestinationStatusChangedEvent;
import com.ventourkids.management.destination.event.DestinationUpdatedEvent;
import com.ventourkids.management.destination.repository.DestinationRepository;
import com.ventourkids.management.destination.service.DestinationDedupeService.DestinationCandidate;
import com.ventourkids.management.destination.service.DestinationDedupeService.DestinationDuplicateMatch;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class DestinationServiceImpl implements DestinationService {

    private final DestinationRepository destinationRepository;
    private final DestinationDedupeService destinationDedupeService;
    private final ApplicationEventPublisher eventPublisher;

    public DestinationServiceImpl(DestinationRepository destinationRepository,
            DestinationDedupeService destinationDedupeService,
            ApplicationEventPublisher eventPublisher) {
        this.destinationRepository = destinationRepository;
        this.destinationDedupeService = destinationDedupeService;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public DestinationResponse create(CreateDestinationRequest req, UUID actorAccountId) {
        assertNoHardDuplicate(toCandidate(req.getName(), req.getPhone(), req.getAddress(),
                req.getLatitude(), req.getLongitude()), null);

        Destination destination = new Destination();
        applyFields(destination, req.getName(), req.getContactFullName(), req.getPhone(), req.getEmail(),
                req.getAddress(), req.getLastUpdatedPrice(), req.getLatitude(), req.getLongitude());
        // Set explicitly rather than relying on the entity field default (ADR-06).
        destination.setStatus(DestinationStatus.ACTIVE);

        Destination saved = destinationRepository.save(destination);
        eventPublisher.publishEvent(new DestinationCreatedEvent(saved.getId(), actorAccountId, Instant.now()));
        return toResponse(saved);
    }

    @Override
    @Transactional
    public DestinationResponse update(UUID id, UpdateDestinationRequest req, UUID actorAccountId) {
        Destination destination = getOrThrow(id);
        assertNoHardDuplicate(toCandidate(req.getName(), req.getPhone(), req.getAddress(),
                req.getLatitude(), req.getLongitude()), id);

        applyFields(destination, req.getName(), req.getContactFullName(), req.getPhone(), req.getEmail(),
                req.getAddress(), req.getLastUpdatedPrice(), req.getLatitude(), req.getLongitude());

        Destination saved = destinationRepository.save(destination);
        eventPublisher.publishEvent(new DestinationUpdatedEvent(saved.getId(), actorAccountId, Instant.now()));
        return toResponse(saved);
    }

    @Override
    public DestinationResponse findById(UUID id) {
        return toResponse(getOrThrow(id));
    }

    @Override
    public List<DestinationResponse> findAll(DestinationStatus statusFilter, String keyword) {
        // Blank keyword is treated as absent; the right derived query is picked here
        // instead of one nullable-parameter JPQL (see DestinationRepository javadoc).
        String normalizedKeyword = StringUtils.hasText(keyword) ? keyword.trim() : null;

        List<Destination> destinations;
        if (statusFilter != null && normalizedKeyword != null) {
            destinations = destinationRepository
                    .findByStatusAndNameContainingIgnoreCaseOrderByNameAsc(statusFilter, normalizedKeyword);
        } else if (statusFilter != null) {
            destinations = destinationRepository.findByStatusOrderByNameAsc(statusFilter);
        } else if (normalizedKeyword != null) {
            destinations = destinationRepository.findByNameContainingIgnoreCaseOrderByNameAsc(normalizedKeyword);
        } else {
            destinations = destinationRepository.findAllByOrderByNameAsc();
        }
        return destinations.stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public DestinationResponse activate(UUID id, UUID actorAccountId) {
        Destination destination = getOrThrow(id);
        if (destination.getStatus() == DestinationStatus.ACTIVE) {
            throw new AppException("DST_ALREADY_ACTIVE", "Destination is already active", HttpStatus.CONFLICT);
        }
        return changeStatus(destination, DestinationStatus.ACTIVE, actorAccountId);
    }

    @Override
    @Transactional
    public DestinationResponse deactivate(UUID id, UUID actorAccountId) {
        Destination destination = getOrThrow(id);
        if (destination.getStatus() == DestinationStatus.INACTIVE) {
            throw new AppException("DST_ALREADY_INACTIVE", "Destination is already inactive", HttpStatus.CONFLICT);
        }
        // No reference check against Activity/TourPackage here — modules creating
        // references enforce "ACTIVE only for new references" themselves (ADR-06).
        return changeStatus(destination, DestinationStatus.INACTIVE, actorAccountId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DestinationDuplicateMatch> checkDuplicates(DestinationCandidate candidate, UUID excludeDestinationId) {
        return destinationDedupeService.findMatches(candidate, excludeDestinationId);
    }

    private void assertNoHardDuplicate(DestinationCandidate candidate, UUID excludeDestinationId) {
        List<DestinationDuplicateMatch> matches = destinationDedupeService.findMatches(candidate, excludeDestinationId);
        DestinationDuplicateMatch hard = matches.stream()
                .filter(m -> DestinationDedupeService.STRENGTH_HARD.equals(m.matchStrength()))
                .findFirst()
                .orElse(null);
        if (hard != null) {
            throw new AppException(
                    "DST_DESTINATION_DUPLICATE",
                    "Đối tác \"" + hard.name() + "\" đã tồn tại — hãy chọn bản ghi có sẵn thay vì tạo mới.",
                    HttpStatus.CONFLICT,
                    destinationDedupeService.toDetails(hard, matches));
        }
    }

    private static DestinationCandidate toCandidate(
            String name, String phone, String address, Double latitude, Double longitude) {
        return new DestinationCandidate(name, address, phone, latitude, longitude);
    }

    private DestinationResponse changeStatus(Destination destination, DestinationStatus toStatus, UUID actorAccountId) {
        DestinationStatus fromStatus = destination.getStatus();
        destination.setStatus(toStatus);
        Destination saved = destinationRepository.save(destination);
        eventPublisher.publishEvent(new DestinationStatusChangedEvent(
                saved.getId(), fromStatus, toStatus, actorAccountId, Instant.now()));
        return toResponse(saved);
    }

    private void applyFields(Destination destination, String name, String contactFullName, String phone,
            String email, String address, java.math.BigDecimal lastUpdatedPrice, Double latitude, Double longitude) {
        destination.setName(name);
        destination.setContactFullName(contactFullName);
        destination.setPhone(phone);
        destination.setEmail(email);
        destination.setAddress(address);
        destination.setLastUpdatedPrice(lastUpdatedPrice);
        destination.setLatitude(latitude);
        destination.setLongitude(longitude);
    }

    private Destination getOrThrow(UUID id) {
        return destinationRepository.findById(id)
                .orElseThrow(() -> new AppException("DST_DESTINATION_NOT_FOUND", "Destination not found",
                        HttpStatus.NOT_FOUND));
    }

    private DestinationResponse toResponse(Destination destination) {
        return new DestinationResponse(
                destination.getId(),
                destination.getName(),
                destination.getContactFullName(),
                destination.getPhone(),
                destination.getEmail(),
                destination.getAddress(),
                destination.getLastUpdatedPrice(),
                destination.getLatitude(),
                destination.getLongitude(),
                destination.getStatus(),
                destination.getCreatedAt(),
                destination.getUpdatedAt());
    }
}
