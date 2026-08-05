package com.ventourkids.features.incident.service;

import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.incident.service.IncidentDisplayContextService.TourDisplay;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link IncidentDisplayContextService} — resolve nhãn tour + tên người báo cáo.
 */
@ExtendWith(MockitoExtension.class)
class IncidentDisplayContextServiceTest {

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private AccountRepository accountRepository;

    private IncidentDisplayContextService service;

    private final UUID planId = UUID.randomUUID();
    private final UUID bookingId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new IncidentDisplayContextService(jdbcTemplate, accountRepository);
    }

    @Test
    void resolveTour_byOperationPlan_whenPlanQueryHasRow() {
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq(planId)))
                .thenReturn(List.of(new TourDisplay("Tour Núi", "Trường A")));

        TourDisplay result = service.resolveTour(bookingId, planId);

        assertThat(result.tourName()).isEqualTo("Tour Núi");
        assertThat(result.schoolName()).isEqualTo("Trường A");
    }

    @Test
    void resolveTour_fallsBackToBooking_whenPlanQueryEmpty() {
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq(planId)))
                .thenReturn(List.of());
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq(bookingId)))
                .thenReturn(List.of(new TourDisplay("Tour Biển", "Trường B")));

        TourDisplay result = service.resolveTour(bookingId, planId);

        assertThat(result.tourName()).isEqualTo("Tour Biển");
        assertThat(result.schoolName()).isEqualTo("Trường B");
    }

    @Test
    void resolveTour_defaultWhenNoIds() {
        TourDisplay result = service.resolveTour(null, null);

        assertThat(result.tourName()).isEqualTo("Chuyến đi");
        assertThat(result.schoolName()).isNull();
    }

    @Test
    void resolveReporterName_unknownWhenNull() {
        assertThat(service.resolveReporterName(null)).isEqualTo("Không rõ");
    }

    @Test
    void resolveReporterName_returnsFullName_whenPresent() {
        UUID reporterId = UUID.randomUUID();
        Account account = new Account();
        account.setFullName("Nguyễn Văn A");
        when(accountRepository.findById(reporterId)).thenReturn(Optional.of(account));

        assertThat(service.resolveReporterName(reporterId)).isEqualTo("Nguyễn Văn A");
    }

    @Test
    void resolveReporterName_fallbackWhenBlankOrAbsent() {
        UUID blankId = UUID.randomUUID();
        Account blank = new Account();
        blank.setFullName("   ");
        when(accountRepository.findById(blankId)).thenReturn(Optional.of(blank));
        assertThat(service.resolveReporterName(blankId)).isEqualTo("Người báo cáo");

        UUID absentId = UUID.randomUUID();
        when(accountRepository.findById(absentId)).thenReturn(Optional.empty());
        assertThat(service.resolveReporterName(absentId)).isEqualTo("Người báo cáo");
    }
}
