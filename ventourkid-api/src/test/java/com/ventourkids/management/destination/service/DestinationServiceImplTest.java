package com.ventourkids.management.destination.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.management.destination.dto.CreateDestinationRequest;
import com.ventourkids.management.destination.dto.DestinationResponse;
import com.ventourkids.management.destination.entity.Destination;
import com.ventourkids.management.destination.entity.DestinationStatus;
import com.ventourkids.management.destination.event.DestinationStatusChangedEvent;
import com.ventourkids.management.destination.repository.DestinationRepository;
import com.ventourkids.management.destination.service.DestinationDedupeService.DestinationDuplicateMatch;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests per KTBMS-DESTINATION-TDD-001 (DST-TC-001/003/004/005/006).
 * Oracle sources are ADR-06 §Decision and KTBMS-DESTINATION-EDS-000 §10 —
 * fresh entity instances per test (Props Isolation, CASE 2.0).
 */
@ExtendWith(MockitoExtension.class)
class DestinationServiceImplTest {

    private static final UUID ACTOR_ACCOUNT_ID = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID DESTINATION_ID = UUID.randomUUID();

    @Mock
    private DestinationRepository destinationRepository;
    @Mock
    private DestinationDedupeService destinationDedupeService;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private DestinationService destinationService;

    @BeforeEach
    void setUp() {
        destinationService = new DestinationServiceImpl(
                destinationRepository, destinationDedupeService, eventPublisher);
    }

    private Destination makeDestination(DestinationStatus status) {
        Destination destination = new Destination();
        destination.setId(DESTINATION_ID);
        destination.setName("Bảo tàng Dân tộc học Việt Nam"); // FX-001
        destination.setAddress("Nguyễn Văn Huyên, Cầu Giấy, Hà Nội");
        destination.setContactFullName("Nguyễn Văn A");
        destination.setPhone("0912345678");
        destination.setEmail("contact@vme.org.vn");
        destination.setStatus(status);
        return destination;
    }

    private CreateDestinationRequest makeCreateRequest() {
        CreateDestinationRequest req = new CreateDestinationRequest();
        req.setName("Bảo tàng Dân tộc học Việt Nam");
        req.setAddress("Nguyễn Văn Huyên, Cầu Giấy, Hà Nội");
        req.setContactFullName("Nguyễn Văn A");
        req.setPhone("0912345678");
        req.setEmail("contact@vme.org.vn");
        return req;
    }

    // DST-TC-001 — Oracle: ADR-06 §Decision (status defaults to ACTIVE on create)
    @Test
    void create_shouldDefaultStatusActive() {
        when(destinationDedupeService.findMatches(any(), isNull())).thenReturn(List.of());
        when(destinationRepository.save(any(Destination.class))).thenAnswer(inv -> inv.getArgument(0));

        DestinationResponse response = destinationService.create(makeCreateRequest(), ACTOR_ACCOUNT_ID);

        assertThat(response.status()).isEqualTo(DestinationStatus.ACTIVE);
        assertThat(response.name()).isEqualTo("Bảo tàng Dân tộc học Việt Nam");
        ArgumentCaptor<Destination> captor = ArgumentCaptor.forClass(Destination.class);
        verify(destinationRepository).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(DestinationStatus.ACTIVE);
    }

    @Test
    void create_whenConSonHardDuplicate_shouldThrowAndNeverSave() {
        UUID existingId = UUID.fromString("72d926d4-1ec2-4e20-9e74-810744878496");
        DestinationDuplicateMatch hard = new DestinationDuplicateMatch(
                existingId,
                "Côn Sơn-Kiếp Bạc",
                "Côn Sơn-Kiếp Bạc, Phường Trần Hưng Đạo, Thành phố Hải Phòng",
                null,
                null,
                21.1443745,
                106.3354348,
                DestinationDedupeService.STRENGTH_HARD,
                "Trùng tên đối tác",
                null);
        when(destinationDedupeService.findMatches(any(), isNull())).thenReturn(List.of(hard));

        CreateDestinationRequest req = new CreateDestinationRequest();
        req.setName("Côn Sơn Kiếp Bạc");
        req.setAddress("Phường Trần Hưng Đạo, Thành phố Hải Phòng, Việt Nam");
        req.setLatitude(21.1492542);
        req.setLongitude(106.3829923);

        AppException exception = assertThrows(AppException.class,
                () -> destinationService.create(req, ACTOR_ACCOUNT_ID));

        assertThat(exception.getCode()).isEqualTo("DST_DESTINATION_DUPLICATE");
        assertThat(exception.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        verify(destinationRepository, never()).save(any());
    }

    // DST-TC-003 — Oracle: ADR-06 §Decision (2-state machine) + EDS-000 §5 event catalog
    @Test
    void deactivate_whenActive_shouldSetInactiveAndPublishEvent() {
        Destination active = makeDestination(DestinationStatus.ACTIVE);
        when(destinationRepository.findById(DESTINATION_ID)).thenReturn(Optional.of(active));
        when(destinationRepository.save(any(Destination.class))).thenAnswer(inv -> inv.getArgument(0));

        DestinationResponse response = destinationService.deactivate(DESTINATION_ID, ACTOR_ACCOUNT_ID);

        assertThat(response.status()).isEqualTo(DestinationStatus.INACTIVE);
        ArgumentCaptor<DestinationStatusChangedEvent> captor = ArgumentCaptor
                .forClass(DestinationStatusChangedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().fromStatus()).isEqualTo(DestinationStatus.ACTIVE);
        assertThat(captor.getValue().toStatus()).isEqualTo(DestinationStatus.INACTIVE);
        assertThat(captor.getValue().actorAccountId()).isEqualTo(ACTOR_ACCOUNT_ID);
        assertThat(captor.getValue().occurredAt()).isBeforeOrEqualTo(Instant.now());
    }

    // DST-TC-004 — Oracle: KTBMS-DESTINATION-EDS-000 §10 (DST_ALREADY_INACTIVE, 409)
    @Test
    void deactivate_whenAlreadyInactive_shouldThrowAndNeverSave() {
        Destination inactive = makeDestination(DestinationStatus.INACTIVE); // FX-002
        when(destinationRepository.findById(DESTINATION_ID)).thenReturn(Optional.of(inactive));

        AppException exception = assertThrows(AppException.class,
                () -> destinationService.deactivate(DESTINATION_ID, ACTOR_ACCOUNT_ID));

        assertThat(exception.getCode()).isEqualTo("DST_ALREADY_INACTIVE");
        assertThat(exception.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        verify(destinationRepository, never()).save(any());
    }

    // DST-TC-005 — Oracle: KTBMS-DESTINATION-EDS-000 §10 (DST_ALREADY_ACTIVE, 409)
    @Test
    void activate_whenAlreadyActive_shouldThrowAndNeverSave() {
        Destination active = makeDestination(DestinationStatus.ACTIVE);
        when(destinationRepository.findById(DESTINATION_ID)).thenReturn(Optional.of(active));

        AppException exception = assertThrows(AppException.class,
                () -> destinationService.activate(DESTINATION_ID, ACTOR_ACCOUNT_ID));

        assertThat(exception.getCode()).isEqualTo("DST_ALREADY_ACTIVE");
        assertThat(exception.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        verify(destinationRepository, never()).save(any());
    }

    // Oracle: KTBMS-DESTINATION-EDS-000 §10 (DST_DESTINATION_NOT_FOUND, 404)
    @Test
    void findById_whenMissing_shouldThrowNotFound() {
        when(destinationRepository.findById(DESTINATION_ID)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> destinationService.findById(DESTINATION_ID));

        assertThat(exception.getCode()).isEqualTo("DST_DESTINATION_NOT_FOUND");
        assertThat(exception.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    // DST-TC-006 — Oracle: KTBMS-DESTINATION-EDS-001 §8.3 (filters delegated to
    // repository queries; service must not re-filter in memory)
    @Test
    void findAll_withStatusAndKeyword_shouldDelegateToCombinedQuery() {
        when(destinationRepository.findByStatusAndNameContainingIgnoreCaseOrderByNameAsc(
                DestinationStatus.ACTIVE, "bảo tàng"))
                .thenReturn(List.of(makeDestination(DestinationStatus.ACTIVE)));

        List<DestinationResponse> responses = destinationService.findAll(DestinationStatus.ACTIVE, "bảo tàng");

        assertThat(responses).hasSize(1);
        verify(destinationRepository).findByStatusAndNameContainingIgnoreCaseOrderByNameAsc(
                DestinationStatus.ACTIVE, "bảo tàng");
        verify(destinationRepository, never()).findAllByOrderByNameAsc();
    }

    // DST-TC-006 (blank-keyword branch) — blank keyword must behave as absent
    @Test
    void findAll_withBlankKeyword_shouldTreatKeywordAsAbsent() {
        when(destinationRepository.findAllByOrderByNameAsc())
                .thenReturn(List.of(makeDestination(DestinationStatus.ACTIVE)));

        List<DestinationResponse> responses = destinationService.findAll(null, "   ");

        assertThat(responses).hasSize(1);
        verify(destinationRepository).findAllByOrderByNameAsc();
    }
}
