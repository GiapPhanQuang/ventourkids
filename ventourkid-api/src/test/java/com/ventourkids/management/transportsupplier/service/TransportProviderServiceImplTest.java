package com.ventourkids.management.transportsupplier.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.management.transportsupplier.dto.CreateTransportProviderRequest;
import com.ventourkids.management.transportsupplier.dto.TransportProviderResponse;
import com.ventourkids.management.transportsupplier.dto.UpdateTransportProviderRequest;
import com.ventourkids.management.transportsupplier.entity.TransportProvider;
import com.ventourkids.management.transportsupplier.entity.TransportProviderStatus;
import com.ventourkids.management.transportsupplier.event.TransportProviderEvents;
import com.ventourkids.management.transportsupplier.repository.TransportProviderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests per KTBMS-RESOURCE-TDD-002 (transport provider). Oracle: ADR-RESOURCE-02
 * (soft state ACTIVE/INACTIVE — không DELETE). Bám implementation thật: DTO POJO, events nested record.
 */
@ExtendWith(MockitoExtension.class)
class TransportProviderServiceImplTest {

    private static final UUID ACTOR_ACCOUNT_ID = UUID.fromString("00000000-0000-0000-0000-0000000000a1");

    @Mock
    private TransportProviderRepository providerRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private TransportProviderService service;

    @BeforeEach
    void setUp() {
        service = new TransportProviderServiceImpl(providerRepository, eventPublisher);
    }

    private TransportProvider makeProvider(TransportProviderStatus status) {
        TransportProvider p = new TransportProvider();
        p.setId(UUID.randomUUID());
        p.setName("Nhà xe Phương Trang");
        p.setStatus(status);
        return p;
    }

    private CreateTransportProviderRequest createRequest() {
        CreateTransportProviderRequest req = new CreateTransportProviderRequest();
        req.setName("  Nhà xe Phương Trang  ");
        req.setContact("   ");
        req.setContactPersonFullName("Nguyễn Văn A");
        return req;
    }

    // Create — name trim, blank→null, status ACTIVE, event Created
    @Test
    void create_shouldTrimNameNullifyBlanksAndPublishEvent() {
        when(providerRepository.save(any(TransportProvider.class))).thenAnswer(inv -> inv.getArgument(0));

        TransportProviderResponse res = service.create(createRequest(), ACTOR_ACCOUNT_ID);

        assertThat(res.name()).isEqualTo("Nhà xe Phương Trang");
        assertThat(res.contact()).isNull();
        assertThat(res.contactPersonFullName()).isEqualTo("Nguyễn Văn A");
        assertThat(res.status()).isEqualTo(TransportProviderStatus.ACTIVE);
        ArgumentCaptor<TransportProviderEvents.Created> captor =
                ArgumentCaptor.forClass(TransportProviderEvents.Created.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().actorAccountId()).isEqualTo(ACTOR_ACCOUNT_ID);
    }

    @Test
    void update_shouldApplyChangesAndPublishUpdatedEvent() {
        TransportProvider existing = makeProvider(TransportProviderStatus.ACTIVE);
        when(providerRepository.findById(existing.getId())).thenReturn(Optional.of(existing));
        when(providerRepository.save(any(TransportProvider.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateTransportProviderRequest req = new UpdateTransportProviderRequest();
        req.setName("Nhà xe Thành Bưởi");
        TransportProviderResponse res = service.update(existing.getId(), req, ACTOR_ACCOUNT_ID);

        assertThat(res.name()).isEqualTo("Nhà xe Thành Bưởi");
        verify(eventPublisher).publishEvent(any(TransportProviderEvents.Updated.class));
    }

    @Test
    void deactivate_whenActive_shouldSetInactiveAndPublishEvent() {
        TransportProvider active = makeProvider(TransportProviderStatus.ACTIVE);
        when(providerRepository.findById(active.getId())).thenReturn(Optional.of(active));
        when(providerRepository.save(any(TransportProvider.class))).thenAnswer(inv -> inv.getArgument(0));

        TransportProviderResponse res = service.deactivate(active.getId(), ACTOR_ACCOUNT_ID);

        assertThat(res.status()).isEqualTo(TransportProviderStatus.INACTIVE);
        ArgumentCaptor<TransportProviderEvents.StatusChanged> captor =
                ArgumentCaptor.forClass(TransportProviderEvents.StatusChanged.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().fromStatus()).isEqualTo("ACTIVE");
        assertThat(captor.getValue().toStatus()).isEqualTo("INACTIVE");
    }

    @Test
    void deactivate_whenAlreadyInactive_shouldThrowConflict() {
        TransportProvider inactive = makeProvider(TransportProviderStatus.INACTIVE);
        when(providerRepository.findById(inactive.getId())).thenReturn(Optional.of(inactive));

        AppException ex = assertThrows(AppException.class,
                () -> service.deactivate(inactive.getId(), ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("TSP_ALREADY_INACTIVE");
        verify(providerRepository, never()).save(any());
    }

    @Test
    void activate_whenAlreadyActive_shouldThrowConflict() {
        TransportProvider active = makeProvider(TransportProviderStatus.ACTIVE);
        when(providerRepository.findById(active.getId())).thenReturn(Optional.of(active));

        AppException ex = assertThrows(AppException.class,
                () -> service.activate(active.getId(), ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("TSP_ALREADY_ACTIVE");
        verify(providerRepository, never()).save(any());
    }

    @Test
    void findById_whenMissing_shouldThrowNotFound() {
        UUID missing = UUID.randomUUID();
        when(providerRepository.findById(missing)).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class, () -> service.findById(missing));

        assertThat(ex.getCode()).isEqualTo("TSP_PROVIDER_NOT_FOUND");
        assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void findAll_shouldPassTrimmedKeywordAndStatusToRepository() {
        when(providerRepository.search(any(), any())).thenReturn(List.of());

        service.findAll(TransportProviderStatus.ACTIVE, "  trang  ");

        ArgumentCaptor<TransportProviderStatus> status = ArgumentCaptor.forClass(TransportProviderStatus.class);
        ArgumentCaptor<String> keyword = ArgumentCaptor.forClass(String.class);
        verify(providerRepository).search(status.capture(), keyword.capture());
        assertThat(status.getValue()).isEqualTo(TransportProviderStatus.ACTIVE);
        assertThat(keyword.getValue()).isEqualTo("%trang%");
    }
}
