package com.ventourkids.features.tourclosing.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.attendance.service.ActualHeadcountService;
import com.ventourkids.features.booking.entity.BookingVersion;
import com.ventourkids.features.booking.entity.BookingVersionStatus;
import com.ventourkids.features.booking.entity.Contract;
import com.ventourkids.features.booking.pricing.ProposalMoney;
import com.ventourkids.features.booking.repository.BookingVersionRepository;
import com.ventourkids.features.booking.repository.ContractRepository;
import com.ventourkids.features.booking.service.ContractExportService;
import com.ventourkids.features.booking.service.ContractTemplateService;
import com.ventourkids.features.tourclosing.dto.TourSettlementResponse;
import com.ventourkids.features.tourclosing.dto.TourSettlementUpsertRequest;
import com.ventourkids.features.tourclosing.entity.SettlementMoneySnapshot;
import com.ventourkids.features.tourclosing.entity.TourSettlement;
import com.ventourkids.features.tourclosing.entity.TourSettlementOutcome;
import com.ventourkids.features.tourclosing.entity.TourSettlementStatus;
import com.ventourkids.features.tourclosing.repository.TourSettlementRepository;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class TourSettlementService {

    private final OperationPlanRepository operationPlanRepository;
    private final BookingVersionRepository bookingVersionRepository;
    private final ContractRepository contractRepository;
    private final ActualHeadcountService actualHeadcountService;
    private final TourSettlementRepository settlementRepository;
    private final ContractTemplateService contractTemplateService;
    private final SettlementAppendixExportService appendixExportService;
    private final ContractExportService contractExportService;

    public TourSettlementService(
            OperationPlanRepository operationPlanRepository,
            BookingVersionRepository bookingVersionRepository,
            ContractRepository contractRepository,
            ActualHeadcountService actualHeadcountService,
            TourSettlementRepository settlementRepository,
            ContractTemplateService contractTemplateService,
            SettlementAppendixExportService appendixExportService,
            ContractExportService contractExportService) {
        this.operationPlanRepository = operationPlanRepository;
        this.bookingVersionRepository = bookingVersionRepository;
        this.contractRepository = contractRepository;
        this.actualHeadcountService = actualHeadcountService;
        this.settlementRepository = settlementRepository;
        this.contractTemplateService = contractTemplateService;
        this.appendixExportService = appendixExportService;
        this.contractExportService = contractExportService;
    }

    @Transactional
    public TourSettlementResponse getOrPreview(UUID operationPlanId) {
        OperationPlan plan = requirePlan(operationPlanId);
        Facts facts = facts(plan);
        TourSettlement row = settlementRepository.findByOperationPlanId(operationPlanId).orElse(null);
        if (row != null && row.getStatus() == TourSettlementStatus.CONFIRMED) {
            return toResponse(row, facts.vehicleCount(), facts.hasActual());
        }
        if (row == null) {
            row = newDraft(plan, facts);
        } else {
            applyLiveFacts(row, facts, false);
        }
        return toResponse(settlementRepository.save(row), facts.vehicleCount(), facts.hasActual());
    }

    @Transactional
    public TourSettlementResponse upsert(UUID operationPlanId, UUID actorId, TourSettlementUpsertRequest request) {
        OperationPlan plan = requirePlan(operationPlanId);
        Facts facts = facts(plan);
        TourSettlement row = settlementRepository.findByOperationPlanId(operationPlanId)
                .orElseGet(() -> newDraft(plan, facts));
        if (row.getStatus() == TourSettlementStatus.CONFIRMED) {
            throw new AppException("SETTLE_ALREADY_CONFIRMED",
                    "Quyết toán đã chốt — không ghi đè hợp đồng, tạo bản ghi mới nếu cần điều chỉnh sau này",
                    HttpStatus.CONFLICT);
        }
        applyLiveFacts(row, facts, false);
        SettlementMoneySnapshot billed = copyPrices(facts.contracted());
        SettlementMoneySnapshot defaultBilled = facts.hasActual() ? facts.actual() : facts.contracted();
        billed.setStudents(request.billedStudents() != null ? request.billedStudents() : defaultBilled.getStudents());
        billed.setTeachers(request.billedTeachers() != null ? request.billedTeachers() : defaultBilled.getTeachers());
        billed.setParents(request.billedParents() != null ? request.billedParents() : defaultBilled.getParents());
        billed.setDepositAmount(facts.contracted().getDepositAmount());
        billed.recomputeTotal();
        row.setBilled(billed);
        if (StringUtils.hasText(request.note())) {
            row.setNote(request.note().trim());
        }
        row.setOutcome(outcomeOf(billed.getTotal(), facts.contracted().getTotal()));
        if (request.confirm()) {
            confirm(row, facts, actorId);
        }
        return toResponse(settlementRepository.save(row), facts.vehicleCount(), facts.hasActual());
    }

    private void confirm(TourSettlement row, Facts facts, UUID actorId) {
        if (!facts.hasActual() && !sameCounts(row.getBilled(), facts.contracted())) {
            throw new AppException("SETTLE_NO_HEADCOUNT",
                    "Chưa có sĩ số HDV. Chỉ được chốt nếu giữ nguyên sĩ số hợp đồng, hoặc chờ HDV khai sĩ số.",
                    HttpStatus.CONFLICT);
        }
        BigDecimal delta = money(row.getBilled().getTotal()).subtract(money(facts.contracted().getTotal()));
        if (delta.signum() != 0) {
            String note = row.getNote() == null ? "" : row.getNote().trim();
            if (note.length() < 10) {
                throw new AppException("SETTLE_NOTE_REQUIRED",
                        "Cần ghi chú ≥ 10 ký tự khi chốt phụ lục / công nợ khác số hợp đồng",
                        HttpStatus.BAD_REQUEST);
            }
        }
        applyLiveFacts(row, facts, false);
        row.setStatus(TourSettlementStatus.CONFIRMED);
        row.setOutcome(outcomeOf(row.getBilled().getTotal(), row.getContracted().getTotal()));
        row.setConfirmedBy(actorId);
        row.setConfirmedAt(Instant.now());
        if (row.getId() == null) {
            row.setId(UUID.randomUUID());
        }
        row.setAppendixHtml(renderAppendixHtml(row, facts, false));
    }

    @Transactional(readOnly = true)
    public byte[] exportAppendixDocx(UUID operationPlanId) {
        OperationPlan plan = requirePlan(operationPlanId);
        Facts facts = facts(plan);
        TourSettlement row = settlementRepository.findByOperationPlanId(operationPlanId).orElse(null);
        String html;
        if (row != null && StringUtils.hasText(row.getAppendixHtml())
                && row.getStatus() == TourSettlementStatus.CONFIRMED) {
            html = row.getAppendixHtml();
        } else {
            TourSettlement source = row != null ? row : newDraft(plan, facts);
            html = renderAppendixHtml(source, facts, true);
        }
        return contractExportService.renderDocxFromHtml(html);
    }

    private TourSettlement newDraft(OperationPlan plan, Facts facts) {
        TourSettlement row = new TourSettlement();
        row.setOperationPlanId(plan.getId());
        row.setBookingId(plan.getBookingId());
        applyLiveFacts(row, facts, true);
        row.setStatus(TourSettlementStatus.DRAFT);
        return row;
    }

    private void applyLiveFacts(TourSettlement row, Facts facts, boolean resetBilledToActual) {
        row.setContractId(facts.contractId());
        row.setContracted(facts.contracted());
        row.setActual(facts.actual());
        if (resetBilledToActual || row.getBilled() == null || row.getBilled().getTotal() == null) {
            SettlementMoneySnapshot source = facts.hasActual() ? facts.actual() : facts.contracted();
            SettlementMoneySnapshot billed = copyPrices(source);
            billed.setDepositAmount(facts.contracted().getDepositAmount());
            billed.recomputeTotal();
            row.setBilled(billed);
        } else {
            SettlementMoneySnapshot billed = row.getBilled();
            billed.setPricePerStudent(facts.contracted().getPricePerStudent());
            billed.setPricePerTeacher(facts.contracted().getPricePerTeacher());
            billed.setPricePerParent(facts.contracted().getPricePerParent());
            billed.setDepositAmount(facts.contracted().getDepositAmount());
            billed.recomputeTotal();
            row.setBilled(billed);
        }
        if (row.getStatus() != TourSettlementStatus.CONFIRMED) {
            row.setOutcome(outcomeOf(row.getBilled().getTotal(), facts.contracted().getTotal()));
        }
    }

    private Facts facts(OperationPlan plan) {
        BookingVersion version = resolveVersion(plan);
        Contract contract = resolveContract(version);
        BigDecimal priceHs = version != null ? ProposalMoney.nz(version.getPricePerStudent()) : BigDecimal.ZERO;
        BigDecimal priceGv = version != null ? ProposalMoney.nz(version.getPricePerTeacher()) : BigDecimal.ZERO;
        BigDecimal pricePh = version != null ? ProposalMoney.nz(version.getPricePerParent()) : BigDecimal.ZERO;
        int contractStudents = version != null ? version.getNumberOfStudents() : 0;
        int contractTeachers = version != null ? version.getNumberOfTeachers() : 0;
        int contractParents = version != null ? version.getNumberOfParents() : 0;
        BigDecimal deposit = BigDecimal.ZERO;
        if (contract != null && contract.getConfirmedDepositAmount() != null) {
            deposit = contract.getConfirmedDepositAmount();
        } else if (version != null) {
            deposit = ProposalMoney.nz(version.getDepositAmount());
        }
        SettlementMoneySnapshot contracted = SettlementMoneySnapshot.of(
                contractStudents, contractTeachers, contractParents, priceHs, priceGv, pricePh, deposit);
        if (contract != null && contract.getConfirmedTotalAmount() != null) {
            contracted.setTotal(money(contract.getConfirmedTotalAmount()));
        }

        List<Map<String, Object>> actualRows = actualHeadcountService.listSubmittedForPlan(plan.getId());
        int actualStudents = 0;
        int actualTeachers = 0;
        int actualParents = 0;
        for (Map<String, Object> row : actualRows) {
            actualStudents += intOrZero(row.get("studentCount"));
            actualTeachers += intOrZero(row.get("teacherCount"));
            actualParents += intOrZero(row.get("parentCount"));
        }
        SettlementMoneySnapshot actual = SettlementMoneySnapshot.of(
                actualStudents, actualTeachers, actualParents, priceHs, priceGv, pricePh, deposit);
        return new Facts(
                contract,
                version,
                contract != null ? contract.getId() : null,
                contracted,
                actual,
                !actualRows.isEmpty(),
                actualRows.size());
    }

    private BookingVersion resolveVersion(OperationPlan plan) {
        if (plan.getBookingVersionId() != null) {
            BookingVersion pinned = bookingVersionRepository.findById(plan.getBookingVersionId()).orElse(null);
            if (pinned != null) {
                return pinned;
            }
        }
        return bookingVersionRepository
                .findByBooking_IdAndStatus(plan.getBookingId(), BookingVersionStatus.ACCEPTED)
                .orElseGet(() -> bookingVersionRepository.findByBooking_IdOrderByVersionNoDesc(plan.getBookingId())
                        .stream()
                        .findFirst()
                        .orElse(null));
    }

    private Contract resolveContract(BookingVersion version) {
        if (version == null) {
            return null;
        }
        List<Contract> contracts = contractRepository.findByBookingVersion_Id(version.getId());
        return contracts.stream()
                .filter(c -> c.getConfirmedTotalAmount() != null)
                .findFirst()
                .orElseGet(() -> contracts.isEmpty() ? null : contracts.get(0));
    }

    private OperationPlan requirePlan(UUID operationPlanId) {
        return operationPlanRepository.findById(operationPlanId)
                .orElseThrow(() -> new AppException("OP_NOT_FOUND", "Operation plan not found", HttpStatus.NOT_FOUND));
    }

    private TourSettlementResponse toResponse(TourSettlement row, int actualVehicleCount, boolean hasActual) {
        BigDecimal delta = money(row.getBilled().getTotal()).subtract(money(row.getContracted().getTotal()));
        return new TourSettlementResponse(
                row.getId(),
                row.getOperationPlanId(),
                row.getBookingId(),
                row.getContractId(),
                row.getContracted().asMap(),
                row.getActual().asMap(),
                row.getBilled().asMap(),
                delta,
                row.getStatus(),
                row.getOutcome(),
                row.getNote(),
                hasActual,
                actualVehicleCount,
                row.getConfirmedBy(),
                row.getConfirmedAt(),
                row.getUpdatedAt(),
                StringUtils.hasText(row.getAppendixHtml()));
    }

    private String renderAppendixHtml(TourSettlement row, Facts facts, boolean draft) {
        Map<String, String> parties = parties(facts);
        return appendixExportService.renderHtml(
                row.getId(),
                row.getContractId() != null ? row.getContractId() : facts.contractId(),
                parties,
                row.getContracted(),
                row.getActual(),
                row.getBilled(),
                row.getOutcome(),
                row.getNote(),
                row.getConfirmedAt(),
                draft);
    }

    private Map<String, String> parties(Facts facts) {
        Map<String, String> parties = new HashMap<>();
        BookingVersion version = facts.version();
        Contract contract = facts.contract();
        if (contract != null && contract.getVariables() != null) {
            parties.putAll(contract.getVariables());
        }
        if (version != null && version.getBooking() != null) {
            parties.putAll(contractTemplateService.resolveVariables(version));
        }
        return parties;
    }

    private static SettlementMoneySnapshot copyPrices(SettlementMoneySnapshot source) {
        return SettlementMoneySnapshot.of(
                source.getStudents(), source.getTeachers(), source.getParents(),
                source.getPricePerStudent(), source.getPricePerTeacher(), source.getPricePerParent(),
                source.getDepositAmount());
    }

    private static TourSettlementOutcome outcomeOf(BigDecimal billed, BigDecimal contracted) {
        int sign = money(billed).subtract(money(contracted)).signum();
        if (sign > 0) {
            return TourSettlementOutcome.APPENDIX_INCREASE;
        }
        if (sign < 0) {
            return TourSettlementOutcome.APPENDIX_DECREASE;
        }
        return TourSettlementOutcome.NO_ADJUSTMENT;
    }

    private static boolean sameCounts(SettlementMoneySnapshot a, SettlementMoneySnapshot b) {
        return a.getStudents() == b.getStudents()
                && a.getTeachers() == b.getTeachers()
                && a.getParents() == b.getParents();
    }

    private static int intOrZero(Object value) {
        return value instanceof Number number ? number.intValue() : 0;
    }

    private static BigDecimal money(BigDecimal value) {
        return ProposalMoney.nz(value).setScale(2, RoundingMode.HALF_UP);
    }

    private record Facts(
            Contract contract,
            BookingVersion version,
            UUID contractId,
            SettlementMoneySnapshot contracted,
            SettlementMoneySnapshot actual,
            boolean hasActual,
            int vehicleCount) {
    }
}
