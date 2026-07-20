package com.ventourkids.management.transportsupplier.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.management.transportsupplier.dto.CreateVehicleTypeRequest;
import com.ventourkids.management.transportsupplier.dto.UpdateVehicleTypeRequest;
import com.ventourkids.management.transportsupplier.dto.VehicleTypeResponse;
import com.ventourkids.management.transportsupplier.entity.VehicleType;
import com.ventourkids.management.transportsupplier.event.VehicleEvents;
import com.ventourkids.management.transportsupplier.repository.VehicleTypeRepository;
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
public class VehicleTypeServiceImpl implements VehicleTypeService {

    private final VehicleTypeRepository vehicleTypeRepository;
    private final ApplicationEventPublisher eventPublisher;

    public VehicleTypeServiceImpl(VehicleTypeRepository vehicleTypeRepository,
            ApplicationEventPublisher eventPublisher) {
        this.vehicleTypeRepository = vehicleTypeRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public VehicleTypeResponse create(CreateVehicleTypeRequest req, UUID actorAccountId) {
        String name = req.getName().trim();
        if (vehicleTypeRepository.existsByNameIgnoreCase(name)) {
            throw new AppException("VHC_TYPE_NAME_DUPLICATE",
                    "A vehicle type with this name already exists", HttpStatus.CONFLICT);
        }
        VehicleType t = new VehicleType();
        t.setName(name);
        t.setCapacity(req.getCapacity());
        t.setLastUpdatedPrice(req.getLastUpdatedPrice());
        VehicleType saved = vehicleTypeRepository.save(t);
        eventPublisher.publishEvent(new VehicleEvents.VehicleTypeCreated(saved.getId(), actorAccountId, Instant.now()));
        return toResponse(saved);
    }

    @Override
    @Transactional
    public VehicleTypeResponse update(UUID id, UpdateVehicleTypeRequest req, UUID actorAccountId) {
        VehicleType t = getOrThrow(id);
        String name = req.getName().trim();
        if (!t.getName().equalsIgnoreCase(name) && vehicleTypeRepository.existsByNameIgnoreCase(name)) {
            throw new AppException("VHC_TYPE_NAME_DUPLICATE",
                    "A vehicle type with this name already exists", HttpStatus.CONFLICT);
        }
        t.setName(name);
        t.setCapacity(req.getCapacity());
        t.setLastUpdatedPrice(req.getLastUpdatedPrice());
        VehicleType saved = vehicleTypeRepository.save(t);
        eventPublisher.publishEvent(new VehicleEvents.VehicleTypeUpdated(saved.getId(), actorAccountId, Instant.now()));
        return toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public VehicleTypeResponse findById(UUID id) {
        return toResponse(getOrThrow(id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<VehicleTypeResponse> findAll(String keyword) {
        // Pattern "%...%" viết thường đã dựng sẵn ở Java — xem TourGuideProfileRepository.search.
        String kw = StringUtils.hasText(keyword) ? "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%" : null;
        return vehicleTypeRepository.search(kw).stream().map(this::toResponse).toList();
    }

    private VehicleType getOrThrow(UUID id) {
        return vehicleTypeRepository.findById(id)
                .orElseThrow(() -> new AppException("VHC_TYPE_NOT_FOUND",
                        "Vehicle type not found", HttpStatus.NOT_FOUND));
    }

    private VehicleTypeResponse toResponse(VehicleType t) {
        return new VehicleTypeResponse(t.getId(), t.getName(), t.getCapacity(), t.getLastUpdatedPrice(),
                t.getCreatedAt(), t.getUpdatedAt());
    }
}
