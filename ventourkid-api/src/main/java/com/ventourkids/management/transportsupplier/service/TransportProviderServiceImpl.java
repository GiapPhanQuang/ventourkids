package com.ventourkids.management.transportsupplier.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.management.transportsupplier.dto.CreateTransportProviderRequest;
import com.ventourkids.management.transportsupplier.dto.TransportProviderResponse;
import com.ventourkids.management.transportsupplier.dto.UpdateTransportProviderRequest;
import com.ventourkids.management.transportsupplier.entity.TransportProvider;
import com.ventourkids.management.transportsupplier.entity.TransportProviderStatus;
import com.ventourkids.management.transportsupplier.event.TransportProviderEvents;
import com.ventourkids.management.transportsupplier.repository.TransportProviderRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class TransportProviderServiceImpl implements TransportProviderService {

    private final TransportProviderRepository providerRepository;
    private final ApplicationEventPublisher eventPublisher;

    public TransportProviderServiceImpl(TransportProviderRepository providerRepository,
            ApplicationEventPublisher eventPublisher) {
        this.providerRepository = providerRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public TransportProviderResponse create(CreateTransportProviderRequest req, UUID actorAccountId) {
        TransportProvider p = new TransportProvider();
        apply(p, req);
        p.setStatus(TransportProviderStatus.ACTIVE);
        TransportProvider saved = providerRepository.save(p);
        eventPublisher.publishEvent(new TransportProviderEvents.Created(saved.getId(), actorAccountId, Instant.now()));
        return toResponse(saved);
    }

    @Override
    @Transactional
    public TransportProviderResponse update(UUID id, UpdateTransportProviderRequest req, UUID actorAccountId) {
        TransportProvider p = getOrThrow(id);
        apply(p, req);
        TransportProvider saved = providerRepository.save(p);
        eventPublisher.publishEvent(new TransportProviderEvents.Updated(saved.getId(), actorAccountId, Instant.now()));
        return toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public TransportProviderResponse findById(UUID id) {
        return toResponse(getOrThrow(id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<TransportProviderResponse> findAll(TransportProviderStatus statusFilter, String keyword) {
        // Pattern "%...%" viết thường đã dựng sẵn ở Java — xem TourGuideProfileRepository.search.
        String kw = StringUtils.hasText(keyword) ? "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%" : null;
        return providerRepository.search(statusFilter, kw).stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional
    public TransportProviderResponse activate(UUID id, UUID actorAccountId) {
        return changeStatus(id, TransportProviderStatus.ACTIVE, actorAccountId,
                "TSP_ALREADY_ACTIVE", "Transport provider is already active");
    }

    @Override
    @Transactional
    public TransportProviderResponse deactivate(UUID id, UUID actorAccountId) {
        return changeStatus(id, TransportProviderStatus.INACTIVE, actorAccountId,
                "TSP_ALREADY_INACTIVE", "Transport provider is already inactive");
    }

    private TransportProviderResponse changeStatus(UUID id, TransportProviderStatus target, UUID actorAccountId,
            String redundantCode, String redundantMsg) {
        TransportProvider p = getOrThrow(id);
        if (p.getStatus() == target) {
            throw new AppException(redundantCode, redundantMsg, HttpStatus.CONFLICT);
        }
        String from = p.getStatus().name();
        p.setStatus(target);
        TransportProvider saved = providerRepository.save(p);
        eventPublisher.publishEvent(new TransportProviderEvents.StatusChanged(
                saved.getId(), from, target.name(), actorAccountId, Instant.now()));
        return toResponse(saved);
    }

    private void apply(TransportProvider p, CreateTransportProviderRequest req) {
        p.setName(req.getName().trim());
        p.setContactPersonFullName(trimToNull(req.getContactPersonFullName()));
        p.setContactPersonGender(trimToNull(req.getContactPersonGender()));
        p.setContact(trimToNull(req.getContact()));
        p.setAddress(trimToNull(req.getAddress()));
    }

    private String trimToNull(String s) {
        return StringUtils.hasText(s) ? s.trim() : null;
    }

    private TransportProvider getOrThrow(UUID id) {
        return providerRepository.findById(id)
                .orElseThrow(() -> new AppException("TSP_PROVIDER_NOT_FOUND",
                        "Transport provider not found", HttpStatus.NOT_FOUND));
    }

    private TransportProviderResponse toResponse(TransportProvider p) {
        return new TransportProviderResponse(p.getId(), p.getName(), p.getContactPersonFullName(),
                p.getContactPersonGender(), p.getContact(), p.getAddress(), p.getStatus(),
                p.getCreatedAt(), p.getUpdatedAt());
    }
}
