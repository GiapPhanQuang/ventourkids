package com.ventourkids.management.transportsupplier.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.management.transportsupplier.dto.CreateVehicleRequest;
import com.ventourkids.management.transportsupplier.dto.UpdateVehicleRequest;
import com.ventourkids.management.transportsupplier.dto.VehicleResponse;
import com.ventourkids.management.transportsupplier.entity.TransportProvider;
import com.ventourkids.management.transportsupplier.entity.TransportProviderStatus;
import com.ventourkids.management.transportsupplier.entity.Vehicle;
import com.ventourkids.management.transportsupplier.entity.VehicleStatus;
import com.ventourkids.management.transportsupplier.entity.VehicleType;
import com.ventourkids.management.transportsupplier.event.VehicleEvents;
import com.ventourkids.management.transportsupplier.repository.TransportProviderRepository;
import com.ventourkids.management.transportsupplier.repository.VehicleRepository;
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
public class VehicleServiceImpl implements VehicleService {

    private final VehicleRepository vehicleRepository;
    private final VehicleTypeRepository vehicleTypeRepository;
    private final TransportProviderRepository providerRepository;
    private final ApplicationEventPublisher eventPublisher;

    public VehicleServiceImpl(VehicleRepository vehicleRepository,
            VehicleTypeRepository vehicleTypeRepository,
            TransportProviderRepository providerRepository,
            ApplicationEventPublisher eventPublisher) {
        this.vehicleRepository = vehicleRepository;
        this.vehicleTypeRepository = vehicleTypeRepository;
        this.providerRepository = providerRepository;
        this.eventPublisher = eventPublisher;
    }

    /** Chuẩn hóa biển số: trim + upper — dùng chung create/update/existsBy. */
    private static String normalizePlate(String plate) {
        return plate == null ? null : plate.trim().toUpperCase(Locale.ROOT);
    }

    @Override
    @Transactional
    public VehicleResponse create(CreateVehicleRequest req, UUID actorAccountId) {
        String plate = normalizePlate(req.getPlateNumber());
        TransportProvider provider = requireActiveProvider(req.getProviderId());
        VehicleType type = requireType(req.getVehicleTypeId());
        if (vehicleRepository.existsByPlateNumber(plate)) {
            throw new AppException("VHC_PLATE_DUPLICATE",
                    "A vehicle with this plate number already exists", HttpStatus.CONFLICT);
        }
        Vehicle v = new Vehicle();
        v.setPlateNumber(plate);
        v.setVehicleType(type);
        v.setProvider(provider);
        v.setStatus(VehicleStatus.ACTIVE);
        Vehicle saved = vehicleRepository.save(v);
        eventPublisher.publishEvent(new VehicleEvents.VehicleCreated(saved.getId(), plate, actorAccountId, Instant.now()));
        return toResponse(saved);
    }

    @Override
    @Transactional
    public VehicleResponse update(UUID id, UpdateVehicleRequest req, UUID actorAccountId) {
        Vehicle v = getOrThrow(id);
        String plate = normalizePlate(req.getPlateNumber());
        if (!v.getPlateNumber().equals(plate) && vehicleRepository.existsByPlateNumber(plate)) {
            throw new AppException("VHC_PLATE_DUPLICATE",
                    "A vehicle with this plate number already exists", HttpStatus.CONFLICT);
        }
        v.setPlateNumber(plate);
        v.setProvider(requireActiveProvider(req.getProviderId()));
        v.setVehicleType(requireType(req.getVehicleTypeId()));
        Vehicle saved = vehicleRepository.save(v);
        eventPublisher.publishEvent(new VehicleEvents.VehicleUpdated(saved.getId(), actorAccountId, Instant.now()));
        return toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public VehicleResponse findById(UUID id) {
        return toResponse(getOrThrow(id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<VehicleResponse> findAll(VehicleStatus statusFilter, UUID providerId, UUID vehicleTypeId, String keyword) {
        // Pattern "%...%" viết thường đã dựng sẵn ở Java — xem TourGuideProfileRepository.search.
        String kw = StringUtils.hasText(keyword) ? "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%" : null;
        return vehicleRepository.search(statusFilter, providerId, vehicleTypeId, kw)
                .stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional
    public VehicleResponse activate(UUID id, UUID actorAccountId) {
        return changeStatus(id, VehicleStatus.ACTIVE, actorAccountId,
                "VHC_ALREADY_ACTIVE", "Vehicle is already active");
    }

    @Override
    @Transactional
    public VehicleResponse deactivate(UUID id, UUID actorAccountId) {
        return changeStatus(id, VehicleStatus.INACTIVE, actorAccountId,
                "VHC_ALREADY_INACTIVE", "Vehicle is already inactive");
    }

    private VehicleResponse changeStatus(UUID id, VehicleStatus target, UUID actorAccountId,
            String redundantCode, String redundantMsg) {
        Vehicle v = getOrThrow(id);
        if (v.getStatus() == target) {
            throw new AppException(redundantCode, redundantMsg, HttpStatus.CONFLICT);
        }
        String from = v.getStatus().name();
        v.setStatus(target);
        Vehicle saved = vehicleRepository.save(v);
        eventPublisher.publishEvent(new VehicleEvents.VehicleStatusChanged(
                saved.getId(), from, target.name(), actorAccountId, Instant.now()));
        return toResponse(saved);
    }

    private TransportProvider requireActiveProvider(UUID providerId) {
        TransportProvider provider = providerRepository.findById(providerId)
                .orElseThrow(() -> new AppException("TSP_PROVIDER_NOT_FOUND",
                        "Transport provider not found", HttpStatus.NOT_FOUND));
        if (provider.getStatus() != TransportProviderStatus.ACTIVE) {
            throw new AppException("VHC_PROVIDER_NOT_ACTIVE",
                    "Cannot register a vehicle under an inactive transport provider",
                    HttpStatus.UNPROCESSABLE_ENTITY);
        }
        return provider;
    }

    private VehicleType requireType(UUID vehicleTypeId) {
        return vehicleTypeRepository.findById(vehicleTypeId)
                .orElseThrow(() -> new AppException("VHC_TYPE_NOT_FOUND",
                        "Vehicle type not found", HttpStatus.NOT_FOUND));
    }

    private Vehicle getOrThrow(UUID id) {
        return vehicleRepository.findById(id)
                .orElseThrow(() -> new AppException("VHC_VEHICLE_NOT_FOUND",
                        "Vehicle not found", HttpStatus.NOT_FOUND));
    }

    private VehicleResponse toResponse(Vehicle v) {
        VehicleType t = v.getVehicleType();
        TransportProvider p = v.getProvider();
        return new VehicleResponse(v.getId(), v.getPlateNumber(), v.getStatus(),
                t.getId(), t.getName(), t.getCapacity(), p.getId(), p.getName(),
                v.getCreatedAt(), v.getUpdatedAt());
    }
}
