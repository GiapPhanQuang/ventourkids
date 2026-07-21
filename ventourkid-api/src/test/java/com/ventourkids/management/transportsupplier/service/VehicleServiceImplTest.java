package com.ventourkids.management.transportsupplier.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.management.transportsupplier.dto.CreateVehicleRequest;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests per KTBMS-RESOURCE-TDD-003 (vehicle). Oracle: ADR-RESOURCE-03 (không tạo xe dưới
 * nhà xe INACTIVE → VHC_PROVIDER_NOT_ACTIVE 422; biển số chuẩn hóa trim+upper, unique).
 */
@ExtendWith(MockitoExtension.class)
class VehicleServiceImplTest {

    private static final UUID ACTOR_ACCOUNT_ID = UUID.fromString("00000000-0000-0000-0000-0000000000a1");

    @Mock
    private VehicleRepository vehicleRepository;
    @Mock
    private VehicleTypeRepository vehicleTypeRepository;
    @Mock
    private TransportProviderRepository providerRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private VehicleService service;

    @BeforeEach
    void setUp() {
        service = new VehicleServiceImpl(vehicleRepository, vehicleTypeRepository,
                providerRepository, eventPublisher);
    }

    private TransportProvider makeProvider(TransportProviderStatus status) {
        TransportProvider p = new TransportProvider();
        p.setId(UUID.randomUUID());
        p.setName("Nhà xe Phương Trang");
        p.setStatus(status);
        return p;
    }

    private VehicleType makeType() {
        VehicleType t = new VehicleType();
        t.setId(UUID.randomUUID());
        t.setName("Xe 45 chỗ");
        t.setCapacity(45);
        return t;
    }

    private Vehicle makeVehicle(VehicleStatus status) {
        Vehicle v = new Vehicle();
        v.setId(UUID.randomUUID());
        v.setPlateNumber("51B-123.45");
        v.setVehicleType(makeType());
        v.setProvider(makeProvider(TransportProviderStatus.ACTIVE));
        v.setStatus(status);
        return v;
    }

    private CreateVehicleRequest createRequest(UUID typeId, UUID providerId, String plate) {
        CreateVehicleRequest req = new CreateVehicleRequest();
        req.setPlateNumber(plate);
        req.setVehicleTypeId(typeId);
        req.setProviderId(providerId);
        return req;
    }

    @Test
    void create_whenProviderActive_shouldNormalizePlateAndPublishEvent() {
        TransportProvider provider = makeProvider(TransportProviderStatus.ACTIVE);
        VehicleType type = makeType();
        when(providerRepository.findById(provider.getId())).thenReturn(Optional.of(provider));
        when(vehicleTypeRepository.findById(type.getId())).thenReturn(Optional.of(type));
        when(vehicleRepository.existsByPlateNumber("51B-123.45")).thenReturn(false);
        when(vehicleRepository.save(any(Vehicle.class))).thenAnswer(inv -> inv.getArgument(0));

        VehicleResponse res = service.create(
                createRequest(type.getId(), provider.getId(), "  51b-123.45 "), ACTOR_ACCOUNT_ID);

        assertThat(res.plateNumber()).isEqualTo("51B-123.45");
        assertThat(res.status()).isEqualTo(VehicleStatus.ACTIVE);
        assertThat(res.vehicleTypeName()).isEqualTo("Xe 45 chỗ");
        assertThat(res.providerName()).isEqualTo("Nhà xe Phương Trang");
        ArgumentCaptor<VehicleEvents.VehicleCreated> captor =
                ArgumentCaptor.forClass(VehicleEvents.VehicleCreated.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().plateNumber()).isEqualTo("51B-123.45");
    }

    @Test
    void create_whenProviderInactive_shouldThrowUnprocessableAndNeverSave() {
        TransportProvider inactive = makeProvider(TransportProviderStatus.INACTIVE);
        when(providerRepository.findById(inactive.getId())).thenReturn(Optional.of(inactive));

        AppException ex = assertThrows(AppException.class, () -> service.create(
                createRequest(UUID.randomUUID(), inactive.getId(), "51B-123.45"), ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("VHC_PROVIDER_NOT_ACTIVE");
        assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        verify(vehicleRepository, never()).save(any());
    }

    @Test
    void create_whenPlateDuplicate_shouldThrowConflictAndNeverSave() {
        TransportProvider provider = makeProvider(TransportProviderStatus.ACTIVE);
        VehicleType type = makeType();
        when(providerRepository.findById(provider.getId())).thenReturn(Optional.of(provider));
        when(vehicleTypeRepository.findById(type.getId())).thenReturn(Optional.of(type));
        when(vehicleRepository.existsByPlateNumber("51B-123.45")).thenReturn(true);

        AppException ex = assertThrows(AppException.class, () -> service.create(
                createRequest(type.getId(), provider.getId(), "51b-123.45"), ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("VHC_PLATE_DUPLICATE");
        assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        verify(vehicleRepository, never()).save(any());
    }

    @Test
    void create_whenProviderNotFound_shouldThrowNotFound() {
        UUID missing = UUID.randomUUID();
        when(providerRepository.findById(missing)).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class, () -> service.create(
                createRequest(UUID.randomUUID(), missing, "51B-123.45"), ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("TSP_PROVIDER_NOT_FOUND");
        assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void create_whenVehicleTypeNotFound_shouldThrowNotFound() {
        TransportProvider provider = makeProvider(TransportProviderStatus.ACTIVE);
        UUID missingType = UUID.randomUUID();
        when(providerRepository.findById(provider.getId())).thenReturn(Optional.of(provider));
        when(vehicleTypeRepository.findById(missingType)).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class, () -> service.create(
                createRequest(missingType, provider.getId(), "51B-123.45"), ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("VHC_TYPE_NOT_FOUND");
        verify(vehicleRepository, never()).save(any());
    }

    @Test
    void deactivate_whenActive_shouldSetInactiveAndPublishEvent() {
        Vehicle active = makeVehicle(VehicleStatus.ACTIVE);
        when(vehicleRepository.findById(active.getId())).thenReturn(Optional.of(active));
        when(vehicleRepository.save(any(Vehicle.class))).thenAnswer(inv -> inv.getArgument(0));

        VehicleResponse res = service.deactivate(active.getId(), ACTOR_ACCOUNT_ID);

        assertThat(res.status()).isEqualTo(VehicleStatus.INACTIVE);
        ArgumentCaptor<VehicleEvents.VehicleStatusChanged> captor =
                ArgumentCaptor.forClass(VehicleEvents.VehicleStatusChanged.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().fromStatus()).isEqualTo("ACTIVE");
        assertThat(captor.getValue().toStatus()).isEqualTo("INACTIVE");
    }

    @Test
    void deactivate_whenAlreadyInactive_shouldThrowConflict() {
        Vehicle inactive = makeVehicle(VehicleStatus.INACTIVE);
        when(vehicleRepository.findById(inactive.getId())).thenReturn(Optional.of(inactive));

        AppException ex = assertThrows(AppException.class,
                () -> service.deactivate(inactive.getId(), ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("VHC_ALREADY_INACTIVE");
        verify(vehicleRepository, never()).save(any());
    }

    @Test
    void findAll_shouldPassFiltersToRepository() {
        UUID providerId = UUID.randomUUID();
        UUID typeId = UUID.randomUUID();
        when(vehicleRepository.search(any(), any(), any(), any())).thenReturn(java.util.List.of());

        service.findAll(VehicleStatus.ACTIVE, providerId, typeId, "  51b  ");

        ArgumentCaptor<String> keyword = ArgumentCaptor.forClass(String.class);
        verify(vehicleRepository).search(eqStatus(VehicleStatus.ACTIVE), eqUuid(providerId),
                eqUuid(typeId), keyword.capture());
        assertThat(keyword.getValue()).isEqualTo("%51b%");
    }

    private static VehicleStatus eqStatus(VehicleStatus s) {
        return org.mockito.ArgumentMatchers.eq(s);
    }

    private static UUID eqUuid(UUID u) {
        return org.mockito.ArgumentMatchers.eq(u);
    }
}
