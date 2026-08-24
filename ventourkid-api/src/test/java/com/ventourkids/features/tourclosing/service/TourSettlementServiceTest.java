package com.ventourkids.features.tourclosing.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.attendance.service.ActualHeadcountService;
import com.ventourkids.features.booking.entity.BookingVersion;
import com.ventourkids.features.booking.entity.BookingVersionStatus;
import com.ventourkids.features.booking.entity.Contract;
import com.ventourkids.features.booking.repository.BookingVersionRepository;
import com.ventourkids.features.booking.repository.ContractRepository;
import com.ventourkids.features.booking.service.ContractExportService;
import com.ventourkids.features.booking.service.ContractTemplateService;
import com.ventourkids.features.tourclosing.dto.TourSettlementUpsertRequest;
import com.ventourkids.features.tourclosing.entity.TourSettlement;
import com.ventourkids.features.tourclosing.entity.TourSettlementOutcome;
import com.ventourkids.features.tourclosing.entity.TourSettlementStatus;
import com.ventourkids.features.tourclosing.repository.TourSettlementRepository;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TourSettlementServiceTest {

    @Mock
    private OperationPlanRepository operationPlanRepository;
    @Mock
    private BookingVersionRepository bookingVersionRepository;
    @Mock
    private ContractRepository contractRepository;
    @Mock
    private ActualHeadcountService actualHeadcountService;
    @Mock
    private TourSettlementRepository settlementRepository;
    @Mock
    private ContractTemplateService contractTemplateService;
    @Mock
    private ContractExportService contractExportService;

    private TourSettlementService service;

    private static final UUID PLAN_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID BOOKING_ID = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final UUID VERSION_ID = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
    private static final UUID ACTOR_ID = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");

    @BeforeEach
    void setUp() {
        service = new TourSettlementService(
                operationPlanRepository,
                bookingVersionRepository,
                contractRepository,
                actualHeadcountService,
                settlementRepository,
                contractTemplateService,
                new SettlementAppendixExportService(),
                contractExportService);
        lenient().when(settlementRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void preview_usesHdvCountsWithoutOverwritingContractTotal() {
        stubPlanAndMoney();
        when(actualHeadcountService.listSubmittedForPlan(PLAN_ID)).thenReturn(List.of(
                Map.of("studentCount", 38, "teacherCount", 2, "parentCount", 0)));
        when(settlementRepository.findByOperationPlanId(PLAN_ID)).thenReturn(Optional.empty());

        var response = service.getOrPreview(PLAN_ID);

        assertThat(response.contracted().get("students")).isEqualTo(40);
        assertThat((BigDecimal) response.contracted().get("total")).isEqualByComparingTo(new BigDecimal("40000000.00"));
        assertThat(response.actual().get("students")).isEqualTo(38);
        assertThat(response.evidence()).hasSize(1);
        assertThat(response.deltaAmount()).isEqualByComparingTo(new BigDecimal("-2000000.00"));
        assertThat(response.outcome()).isEqualTo(TourSettlementOutcome.APPENDIX_DECREASE);
        assertThat(response.status()).isEqualTo(TourSettlementStatus.DRAFT);
    }

    @Test
    void confirm_requiresNoteWhenDeltaIsNotZero() {
        stubPlanAndMoney();
        when(actualHeadcountService.listSubmittedForPlan(PLAN_ID)).thenReturn(List.of(
                Map.of("studentCount", 38, "teacherCount", 2, "parentCount", 0)));
        when(settlementRepository.findByOperationPlanId(PLAN_ID)).thenReturn(Optional.empty());

        assertThrows(AppException.class, () -> service.upsert(PLAN_ID, ACTOR_ID,
                new TourSettlementUpsertRequest(38, 2, 0, "ngan", true)));
    }

    @Test
    void confirm_freezesBilledCountsAndDoesNotTouchContractEntity() {
        stubPlanAndMoney();
        when(actualHeadcountService.listSubmittedForPlan(PLAN_ID)).thenReturn(List.of(
                Map.of("studentCount", 38, "teacherCount", 2, "parentCount", 0)));
        when(settlementRepository.findByOperationPlanId(PLAN_ID)).thenReturn(Optional.empty());

        var response = service.upsert(PLAN_ID, ACTOR_ID,
                new TourSettlementUpsertRequest(38, 2, 0, "Hai em om khong di, giam theo HDV", true));

        assertThat(response.status()).isEqualTo(TourSettlementStatus.CONFIRMED);
        assertThat(response.billed().get("students")).isEqualTo(38);
        assertThat(response.outcome()).isEqualTo(TourSettlementOutcome.APPENDIX_DECREASE);
        assertThat(response.appendixGenerated()).isTrue();
        ArgumentCaptor<TourSettlement> captor = ArgumentCaptor.forClass(TourSettlement.class);
        org.mockito.Mockito.verify(settlementRepository, org.mockito.Mockito.atLeastOnce()).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(TourSettlementStatus.CONFIRMED);
        assertThat(captor.getValue().getAppendixHtml()).contains("PHỤ LỤC");
        assertThat(captor.getValue().getAppendixHtml()).contains("38");
    }

    @Test
    void exportAppendix_usesFrozenHtmlAfterConfirm() {
        stubPlanAndMoney();
        when(actualHeadcountService.listSubmittedForPlan(PLAN_ID)).thenReturn(List.of(
                Map.of("studentCount", 38, "teacherCount", 2, "parentCount", 0)));
        TourSettlement confirmed = new TourSettlement();
        confirmed.setId(UUID.fromString("ffffffff-ffff-ffff-ffff-ffffffffffff"));
        confirmed.setStatus(TourSettlementStatus.CONFIRMED);
        confirmed.setAppendixHtml("<html><body><h1>PHỤ LỤC ĐÃ CHỐT</h1></body></html>");
        confirmed.setContracted(com.ventourkids.features.tourclosing.entity.SettlementMoneySnapshot.of(
                40, 2, 0, new BigDecimal("1000000"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("12000000")));
        confirmed.setActual(com.ventourkids.features.tourclosing.entity.SettlementMoneySnapshot.of(
                38, 2, 0, new BigDecimal("1000000"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("12000000")));
        confirmed.setBilled(confirmed.getActual());
        when(settlementRepository.findByOperationPlanId(PLAN_ID)).thenReturn(Optional.of(confirmed));
        when(contractExportService.renderDocxFromHtml(any())).thenReturn(new byte[] { 0x50, 0x4B });

        byte[] docx = service.exportAppendixDocx(PLAN_ID);

        assertThat(docx).startsWith((byte) 0x50, (byte) 0x4B);
        org.mockito.Mockito.verify(contractExportService).renderDocxFromHtml("<html><body><h1>PHỤ LỤC ĐÃ CHỐT</h1></body></html>");
    }

    private void stubPlanAndMoney() {
        OperationPlan plan = new OperationPlan();
        plan.setId(PLAN_ID);
        plan.setBookingId(BOOKING_ID);
        plan.setBookingVersionId(VERSION_ID);
        when(operationPlanRepository.findById(PLAN_ID)).thenReturn(Optional.of(plan));

        BookingVersion version = new BookingVersion();
        version.setId(VERSION_ID);
        version.setNumberOfStudents(40);
        version.setNumberOfTeachers(2);
        version.setNumberOfParents(0);
        version.setPricePerStudent(new BigDecimal("1000000"));
        version.setPricePerTeacher(BigDecimal.ZERO);
        version.setPricePerParent(BigDecimal.ZERO);
        version.setDepositAmount(new BigDecimal("12000000"));
        version.setStatus(BookingVersionStatus.ACCEPTED);
        when(bookingVersionRepository.findById(VERSION_ID)).thenReturn(Optional.of(version));

        Contract contract = new Contract();
        contract.setId(UUID.fromString("eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee"));
        contract.setConfirmedTotalAmount(new BigDecimal("40000000"));
        contract.setConfirmedDepositAmount(new BigDecimal("12000000"));
        when(contractRepository.findByBookingVersion_Id(VERSION_ID)).thenReturn(List.of(contract));
    }
}
