package com.ventourkids.features.booking.service;

import com.ventourkids.features.booking.dto.ContractResponse;
import com.ventourkids.features.booking.dto.UpdateContractClausesRequest;
import com.ventourkids.features.booking.entity.ContractStatus;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/**
 * Vòng đời hợp đồng theo ADR-ALT-02 (duyệt TRƯỚC khi ký):
 * DRAFT → submitReview → PENDING_REVIEW | APPROVED_FOR_SIGNING → attachSignedFile → SIGNED → finalize.
 */
public interface ContractService {
    /** Tour Manager queue — PendingContractsPage (status=PENDING_REVIEW: duyệt nội dung trước ký). */
    List<ContractResponse> findByStatus(ContractStatus status);

    /**
     * Tạo Contract DRAFT (chưa có file ký; ADR-04 §4 single-active-contract vẫn áp dụng).
     * Đường chuẩn: sinh từ template ACTIVE (snapshot clause + resolve biến số — ADR-ALT-03);
     * {@code content} tường minh tạo hợp đồng tự soạn (không clause → luôn phải TM duyệt).
     */
    ContractResponse createDraft(UUID bookingVersionId, UUID contractTemplateId, String content, UUID salesProfileId,
            UUID actorAccountId);

    /**
     * Gửi duyệt nội dung (routing có điều kiện — BR-ALT-06): khớp template + dưới ngưỡng + kênh
     * ONLINE → auto APPROVED_FOR_SIGNING; ngược lại → PENDING_REVIEW chờ Tour Manager.
     */
    ContractResponse submitReview(UUID contractId, UUID salesProfileId, UUID actorAccountId);

    /** Đính bản scan đã ký — BR-ALT-05: chỉ khi APPROVED_FOR_SIGNING; sau khi đính → SIGNED. */
    ContractResponse attachSignedFile(UUID contractId, MultipartFile file, UUID actorProfileId,
            java.util.Set<String> actorRoles, UUID actorAccountId);

    /**
     * Hoàn tất hợp đồng SIGNED. Kênh OFFLINE: bản ký = trường chấp nhận đề xuất
     * (contract-as-acceptance) → PROPOSAL_ACCEPTED rồi TOUR_CONFIRMED; kênh ONLINE: TOUR_CONFIRMED.
     * Cả hai: tạo OperationPlan (BR-30, idempotent).
     */
    ContractResponse finalizeSignedContract(UUID contractId, UUID salesProfileId, UUID actorAccountId);

    /** TM duyệt NỘI DUNG trước ký: PENDING_REVIEW → APPROVED_FOR_SIGNING. */
    ContractResponse approve(UUID contractId, UUID tourManagerProfileId, UUID actorAccountId);

    /** TM từ chối nội dung: PENDING_REVIEW → DRAFT kèm lý do (sale sửa tiếp). */
    ContractResponse reject(UUID contractId, String reason, UUID tourManagerProfileId, UUID actorAccountId);

    /**
     * Sale sửa câu chữ điều khoản (chỉ khi DRAFT, chỉ clause editable=true) — thay cho việc tải file
     * Word về sửa tay rồi upload lại, giữ được cơ chế so khớp mẫu chuẩn (computeDeviatedIndexes).
     */
    ContractResponse updateClauses(UUID contractId, UpdateContractClausesRequest request, UUID salesProfileId,
            UUID actorAccountId);

    ContractResponse findById(UUID contractId, UUID actorProfileId, java.util.Set<String> actorRoles);

    /** Contract đang sống (không REJECTED) của một booking version — null nếu chưa có. */
    ContractResponse findActiveByBookingVersion(UUID bookingVersionId, UUID actorProfileId,
            java.util.Set<String> actorRoles);

    /** File Word .doc render server-side (ADR-ALT-03) — sale in/chỉnh rồi ký với trường. */
    byte[] exportDoc(UUID contractId);
}
