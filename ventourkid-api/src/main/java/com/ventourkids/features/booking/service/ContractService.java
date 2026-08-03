package com.ventourkids.features.booking.service;

import com.ventourkids.features.booking.dto.ContractResponse;
import com.ventourkids.features.booking.dto.UpdateContractClausesRequest;
import com.ventourkids.features.booking.entity.ContractStatus;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/**
 * Vòng đời hợp đồng rút gọn:
 * shell (APPROVED_FOR_SIGNING) → attachSignedFile → SIGNED → finalize.
 * API legacy template/submitReview/approve vẫn giữ cho dữ liệu cũ.
 */
public interface ContractService {
    /** Tour Manager queue — legacy PENDING_REVIEW (không còn dùng trên UI chuẩn). */
    List<ContractResponse> findByStatus(ContractStatus status);

    /**
     * Tạo contract (ADR-04 §4 single-active vẫn áp dụng).
     * Đường chuẩn: không content / không templateId → shell {@code APPROVED_FOR_SIGNING} sẵn upload bản ký.
     * Legacy: {@code contractTemplateId} → DRAFT từ template; {@code content} → DRAFT tự soạn.
     */
    ContractResponse createDraft(UUID bookingVersionId, UUID contractTemplateId, String content, UUID salesProfileId,
            UUID actorAccountId);

    /**
     * Legacy — gửi duyệt nội dung (routing có điều kiện). Không còn dùng trên đường chuẩn upload-only.
     */
    ContractResponse submitReview(UUID contractId, UUID salesProfileId, UUID actorAccountId);

    /** Đính bản scan đã ký (PDF ≤10MB) → SIGNED. Cho phép DRAFT / PENDING_REVIEW / APPROVED_FOR_SIGNING. */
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
