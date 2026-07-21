package com.ventourkids.management.transportsupplier.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.management.transportsupplier.dto.CreateVehicleTypeRequest;
import com.ventourkids.management.transportsupplier.dto.UpdateVehicleTypeRequest;
import com.ventourkids.management.transportsupplier.dto.VehicleTypeResponse;
import com.ventourkids.management.transportsupplier.entity.VehicleType;
import com.ventourkids.management.transportsupplier.event.VehicleEvents;
import com.ventourkids.management.transportsupplier.repository.VehicleTypeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests per KTBMS-RESOURCE-TDD-003 (vehicle type). Oracle: ADR-RESOURCE-03
 * (danh mục thuần — không state machine; capacity là căn cứ BR-32; tên unique case-insensitive).
 */
@ExtendWith(MockitoExtension.class)
class VehicleTypeServiceImplTest {

    private static final UUID ACTOR_ACCOUNT_ID = UUID.fromString("00000000-0000-0000-0000-0000000000a1");

    @Mock
    private VehicleTypeRepository vehicleTypeRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private VehicleTypeService service;

    @BeforeEach
    void setUp() {
        service = new VehicleTypeServiceImpl(vehicleTypeRepository, eventPublisher);
    }

    private VehicleType makeType(String name) {
        VehicleType t = new VehicleType();
        t.setId(UUID.randomUUID());
        t.setName(name);
        t.setCapacity(45);
        return t;
    }

    private CreateVehicleTypeRequest createRequest(String name, int capacity) {
        CreateVehicleTypeRequest req = new CreateVehicleTypeRequest();
        req.setName(name);
        req.setCapacity(capacity);
        req.setLastUpdatedPrice(new BigDecimal("3500000"));
        return req;
    }

    @Test
    void create_shouldTrimNameAndPersistCapacityWithEvent() {
        when(vehicleTypeRepository.existsByNameIgnoreCase("Xe 45 chỗ")).thenReturn(false);
        when(vehicleTypeRepository.save(any(VehicleType.class))).thenAnswer(inv -> inv.getArgument(0));

        VehicleTypeResponse res = service.create(createRequest("  Xe 45 chỗ  ", 45), ACTOR_ACCOUNT_ID);

        assertThat(res.name()).isEqualTo("Xe 45 chỗ");
        assertThat(res.capacity()).isEqualTo(45);
        assertThat(res.lastUpdatedPrice()).isEqualByComparingTo("3500000");
        verify(eventPublisher).publishEvent(any(VehicleEvents.VehicleTypeCreated.class));
    }

    @Test
    void create_whenNameDuplicate_shouldThrowConflict() {
        when(vehicleTypeRepository.existsByNameIgnoreCase("Xe 45 chỗ")).thenReturn(true);

        AppException ex = assertThrows(AppException.class,
                () -> service.create(createRequest("Xe 45 chỗ", 45), ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("VHC_TYPE_NAME_DUPLICATE");
        assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        verify(vehicleTypeRepository, never()).save(any());
    }

    // Đổi tên trùng chính nó (case-insensitive) → KHÔNG kiểm tra duplicate
    @Test
    void update_keepingSameNameCaseInsensitive_shouldNotCheckDuplicate() {
        VehicleType existing = makeType("Xe 45 chỗ");
        when(vehicleTypeRepository.findById(existing.getId())).thenReturn(Optional.of(existing));
        when(vehicleTypeRepository.save(any(VehicleType.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateVehicleTypeRequest req = new UpdateVehicleTypeRequest();
        req.setName("  xe 45 chỗ  ");
        req.setCapacity(47);
        VehicleTypeResponse res = service.update(existing.getId(), req, ACTOR_ACCOUNT_ID);

        assertThat(res.capacity()).isEqualTo(47);
        verify(vehicleTypeRepository, never()).existsByNameIgnoreCase(anyString());
    }

    @Test
    void update_toDifferentDuplicateName_shouldThrowConflict() {
        VehicleType existing = makeType("Xe 45 chỗ");
        when(vehicleTypeRepository.findById(existing.getId())).thenReturn(Optional.of(existing));
        when(vehicleTypeRepository.existsByNameIgnoreCase("Xe 29 chỗ")).thenReturn(true);

        UpdateVehicleTypeRequest req = new UpdateVehicleTypeRequest();
        req.setName("Xe 29 chỗ");
        req.setCapacity(29);

        AppException ex = assertThrows(AppException.class,
                () -> service.update(existing.getId(), req, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("VHC_TYPE_NAME_DUPLICATE");
        verify(vehicleTypeRepository, never()).save(any());
    }

    @Test
    void findById_whenMissing_shouldThrowNotFound() {
        UUID missing = UUID.randomUUID();
        when(vehicleTypeRepository.findById(missing)).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class, () -> service.findById(missing));

        assertThat(ex.getCode()).isEqualTo("VHC_TYPE_NOT_FOUND");
        assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
    }
}
