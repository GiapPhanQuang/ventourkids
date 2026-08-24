package com.ventourkids.features.booking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingStatus;
import com.ventourkids.features.booking.entity.BookingTransferHistory;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.booking.repository.BookingTransferHistoryRepository;
import com.ventourkids.features.identity.entity.AccountStatus;
import com.ventourkids.features.identity.entity.SalesStaffProfile;
import com.ventourkids.features.identity.repository.SalesStaffProfileRepository;
import org.springframework.http.HttpStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * ADR-ALT-ASSIGN: Xử lý toàn bộ logic phân công Booking cho Sales Staff.
 * <p>
 * Thuật toán Load-balancing:
 * 1. Lấy tất cả Sale ACTIVE, loại trừ các Sale đã từ chối booking này ({@code declinedBySalesIds}).
 * 2. Sắp xếp theo số booking đang xử lý (ACTIVE/IN_CONSULTATION) tăng dần.
 *    Tiebreaker: {@code lastAssignedAt} cũ nhất (hoặc NULL được ưu tiên).
 * 3. Gán cho Sale đứng đầu danh sách và CLAIM → IN_CONSULTATION (đã nhận xử lý).
 * <p>
 * Nếu pool trống (tất cả đều đã từ chối) → booking giữ nguyên không có người nhận,
 * bắn sự kiện cảnh báo để Manager xử lý thủ công.
 */
@Service
public class BookingAssignmentService {

    private static final Logger log = LoggerFactory.getLogger(BookingAssignmentService.class);

    private final SalesStaffProfileRepository salesStaffProfileRepository;
    private final BookingRepository bookingRepository;
    private final BookingTransferHistoryRepository transferHistoryRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final BookingStateMachine bookingStateMachine;

    public BookingAssignmentService(SalesStaffProfileRepository salesStaffProfileRepository,
            BookingRepository bookingRepository,
            BookingTransferHistoryRepository transferHistoryRepository,
            ApplicationEventPublisher eventPublisher,
            BookingStateMachine bookingStateMachine) {
        this.salesStaffProfileRepository = salesStaffProfileRepository;
        this.bookingRepository = bookingRepository;
        this.transferHistoryRepository = transferHistoryRepository;
        this.eventPublisher = eventPublisher;
        this.bookingStateMachine = bookingStateMachine;
    }

    /**
     * Tự động phân công booking cho Sale phù hợp nhất theo Load-balancing.
     * Gọi sau khi Trường tạo booking ONLINE (lần đầu gán).
     *
     * @return Sale được gán, hoặc empty nếu không tìm được ai.
     */
    public Optional<SalesStaffProfile> autoAssign(Booking booking) {
        return doAssign(booking, null, BookingTransferHistory.AssignmentType.AUTO_ASSIGN, null, null);
    }

    /**
     * Sale từ chối (bận): ghi nhận người từ chối, sau đó tự động gán sang người tiếp theo.
     *
     * @param decliningProfileId  ID của Sale vừa từ chối
     * @param decliningAccountId  Account ID của Sale từ chối (để lưu audit)
     * @param reason              Lý do bận / chuyển giao (bắt buộc)
     * @return Sale mới được gán, hoặc empty nếu pool đã cạn.
     */
    public Optional<SalesStaffProfile> reassignOnDecline(Booking booking, UUID decliningProfileId,
            UUID decliningAccountId, String reason) {
        // Ghi nhận người từ chối vào danh sách loại trừ
        List<UUID> declined = new ArrayList<>(booking.getDeclinedBySalesIds());
        if (!declined.contains(decliningProfileId)) {
            declined.add(decliningProfileId);
        }
        booking.setDeclinedBySalesIds(declined);

        UUID previousSalesId = decliningProfileId;
        booking.setSalesStaffProfileId(null);

        return doAssign(booking, previousSalesId, BookingTransferHistory.AssignmentType.SALE_DECLINE,
                decliningAccountId, reason);
    }

    /**
     * Manager chủ động gán booking sang một Sale cụ thể (override không dùng round-robin).
     *
     * @param toSalesProfileId   ID của Sale muốn gán đến
     * @param managerAccountId   Account ID của Manager
     * @param reason             Lý do chuyển giao
     */
    public void managerReassign(Booking booking, UUID toSalesProfileId, UUID managerAccountId, String reason) {
        SalesStaffProfile newSales = salesStaffProfileRepository.findById(toSalesProfileId)
                .orElseThrow(() -> new AppException(
                        "BKG_SALES_NOT_FOUND", "Sales staff not found",
                        HttpStatus.NOT_FOUND));

        UUID previousSalesId = booking.getSalesStaffProfileId();
        if (newSales.getId().equals(previousSalesId)) {
            throw new AppException("BKG_SALES_UNCHANGED",
                    "Choose a different sales staff member", HttpStatus.CONFLICT);
        }
        if (newSales.getAccount() == null || newSales.getAccount().getStatus() != AccountStatus.ACTIVE) {
            throw new AppException("BKG_SALES_INACTIVE",
                    "Sales staff account is not active", HttpStatus.CONFLICT);
        }
        booking.setSalesStaffProfileId(newSales.getId());
        // Cập nhật lastAssignedAt của Sales mới
        newSales.setLastAssignedAt(Instant.now());
        salesStaffProfileRepository.save(newSales);

        // Lưu lịch sử chuyển giao
        BookingTransferHistory history = BookingTransferHistory.ofManagerReassign(
                booking.getId(), previousSalesId, newSales.getId(), managerAccountId, reason);
        transferHistoryRepository.save(history);

        // Bắn sự kiện để gửi notification cho 2 bên
        eventPublisher.publishEvent(new BookingAssignedEvent(
                booking.getId(), previousSalesId, newSales.getId(),
                BookingTransferHistory.AssignmentType.MANAGER_REASSIGN, managerAccountId));

        log.info("Manager {} reassigned booking {} from Sales {} to Sales {}",
                managerAccountId, booking.getId(), previousSalesId, newSales.getId());
    }

    // -------------------------------------------------------------------------
    // Internal helpers
    // -------------------------------------------------------------------------

    private Optional<SalesStaffProfile> doAssign(Booking booking, UUID previousSalesId,
            BookingTransferHistory.AssignmentType type, UUID triggerAccountId, String reason) {

        List<UUID> excludedIds = new ArrayList<>(booking.getDeclinedBySalesIds());
        // Đảm bảo không gán lại cho người hiện tại nếu đang có
        if (booking.getSalesStaffProfileId() != null) {
            excludedIds.add(booking.getSalesStaffProfileId());
        }
        // JPA không nhận empty collection trong IN clause — thêm UUID giả
        if (excludedIds.isEmpty()) {
            excludedIds.add(UUID.fromString("00000000-0000-0000-0000-000000000000"));
        }

        List<SalesStaffProfile> candidates = salesStaffProfileRepository
                .findAllActiveSortedByWorkload(excludedIds);

        if (candidates.isEmpty()) {
            log.warn("No available Sales Staff to auto-assign booking {}. All candidates declined. Manager intervention required.",
                    booking.getId());
            // Lưu lịch sử gán thất bại
            BookingTransferHistory failedHistory = switch (type) {
                case SALE_DECLINE -> BookingTransferHistory.ofSaleDecline(
                        booking.getId(), previousSalesId, null, triggerAccountId, reason);
                case MANAGER_REASSIGN -> BookingTransferHistory.ofManagerReassign(
                        booking.getId(), previousSalesId, null, triggerAccountId, reason);
                default -> BookingTransferHistory.ofAutoAssign(booking.getId(), previousSalesId, null);
            };
            transferHistoryRepository.save(failedHistory);
            eventPublisher.publishEvent(new BookingAssignedEvent(
                    booking.getId(), previousSalesId, null, type, triggerAccountId));
            return Optional.empty();
        }

        SalesStaffProfile chosen = candidates.get(0);
        booking.setSalesStaffProfileId(chosen.getId());
        chosen.setLastAssignedAt(Instant.now());
        salesStaffProfileRepository.save(chosen);

        // Gán người phụ trách = đã nhận xử lý (cùng CLAIM với manager assign thủ công).
        if (booking.getStatus() == BookingStatus.PENDING) {
            UUID salesAccountId = chosen.getAccount() != null ? chosen.getAccount().getId() : triggerAccountId;
            bookingStateMachine.transition(booking, BookingTransitionEvent.CLAIM,
                    Set.of("SYSTEM"), salesAccountId, type.name());
        }

        // Lưu lịch sử chuyển giao
        BookingTransferHistory history = switch (type) {
            case SALE_DECLINE -> BookingTransferHistory.ofSaleDecline(
                    booking.getId(), previousSalesId, chosen.getId(), triggerAccountId, reason);
            case MANAGER_REASSIGN -> BookingTransferHistory.ofManagerReassign(
                    booking.getId(), previousSalesId, chosen.getId(), triggerAccountId, reason);
            default -> BookingTransferHistory.ofAutoAssign(booking.getId(), previousSalesId, chosen.getId());
        };
        transferHistoryRepository.save(history);

        // Bắn sự kiện để gửi notification
        eventPublisher.publishEvent(new BookingAssignedEvent(
                booking.getId(), previousSalesId, chosen.getId(), type, triggerAccountId));

        log.info("Auto-assigned booking {} (type={}) to Sales {} (was {})",
                booking.getId(), type, chosen.getId(), previousSalesId);
        return Optional.of(chosen);
    }
}
