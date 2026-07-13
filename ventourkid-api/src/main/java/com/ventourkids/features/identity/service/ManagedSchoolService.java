package com.ventourkids.features.identity.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.School;
import com.ventourkids.features.identity.entity.SchoolRepresentativeProfile;
import com.ventourkids.features.identity.entity.SchoolStatus;
import com.ventourkids.features.identity.repository.SchoolRepository;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import com.ventourkids.management.schoolanchor.SchoolAnchorService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Trường "managed" (ADR-ALT-01, THỬ NGHIỆM — chờ auth-dev sign-off vì ghi vào bảng của
 * Identity context): trường KHÔNG dùng hệ thống, do Sales tạo cùng người liên hệ để phục vụ
 * booking kênh OFFLINE. Người liên hệ = SchoolRepresentativeProfile với account = null;
 * khi trường onboard sau này chỉ cần gắn account vào profile có sẵn (không migrate dữ liệu).
 */
@Service
public class ManagedSchoolService {

    private final SchoolRepository schoolRepository;
    private final SchoolRepresentativeProfileRepository profileRepository;
    private final SchoolAnchorService schoolAnchorService;

    public ManagedSchoolService(SchoolRepository schoolRepository,
            SchoolRepresentativeProfileRepository profileRepository,
            SchoolAnchorService schoolAnchorService) {
        this.schoolRepository = schoolRepository;
        this.profileRepository = profileRepository;
        this.schoolAnchorService = schoolAnchorService;
    }

    public record CreateManagedSchoolRequest(String name, String addressLine, String phone, String email,
            String contactFullName, String contactPositionTitle, String contactPhone, String contactEmail) {
    }

    public record ManagedSchoolResponse(UUID schoolId, String schoolName, String schoolStatus,
            UUID profileId, String contactFullName, String contactPhone, boolean hasAccount) {
    }

    @Transactional
    public ManagedSchoolResponse create(CreateManagedSchoolRequest req, UUID actorAccountId) {
        requireText(req.name(), "Tên trường");
        requireText(req.addressLine(), "Địa chỉ trường");
        requireText(req.phone(), "Số điện thoại trường");
        requireText(req.contactFullName(), "Họ tên người liên hệ");
        requireText(req.contactPhone(), "SĐT người liên hệ");

        // Chống trùng đơn giản theo tên (chuẩn hoá dedupe key đầy đủ để Phase 2).
        schoolRepository.findFirstByNameIgnoreCase(req.name().trim()).ifPresent(existing -> {
            throw new AppException("IAM_SCHOOL_DUPLICATE",
                    "Trường \"" + existing.getName() + "\" đã tồn tại (id: " + existing.getId()
                            + ") — hãy chọn trường có sẵn thay vì tạo mới.",
                    HttpStatus.CONFLICT);
        });

        School school = new School();
        school.setName(req.name().trim());
        school.setAddressLine(req.addressLine().trim());
        school.setPhone(req.phone().trim());
        school.setEmail(blankToNull(req.email()));
        school.setStatus(SchoolStatus.PENDING_VERIFICATION);
        school = schoolRepository.save(school);

        SchoolRepresentativeProfile profile = new SchoolRepresentativeProfile();
        profile.setAccount(null); // managed — trường không dùng hệ thống
        profile.setCreatedByAccountId(actorAccountId);
        profile.setSchool(school);
        profile.setFullName(req.contactFullName().trim());
        profile.setPositionTitle(req.contactPositionTitle() != null && !req.contactPositionTitle().isBlank()
                ? req.contactPositionTitle().trim() : "Người liên hệ");
        profile.setContactPhone(req.contactPhone().trim());
        profile.setContactEmail(blankToNull(req.contactEmail()));
        profile = profileRepository.save(profile);

        // Tạo điểm-neo đón/trả cho trường ngay khi tạo (ADR-BOOKING-student-pickup-dropoff-and-school-anchor).
        schoolAnchorService.ensureAnchor(school.getId(), school.getName(), school.getAddressLine());

        return toResponse(school, profile);
    }

    /** Tìm trường theo tên (mọi status) kèm danh sách người liên hệ — màn chọn-trước-tạo-sau. */
    @Transactional(readOnly = true)
    public List<ManagedSchoolResponse> search(String query) {
        String q = query == null ? "" : query.trim();
        if (q.isEmpty()) {
            return List.of();
        }
        return schoolRepository.findTop20ByNameContainingIgnoreCaseOrderByNameAsc(q).stream()
                .flatMap(school -> {
                    List<SchoolRepresentativeProfile> profiles = profileRepository.findBySchool_Id(school.getId());
                    if (profiles.isEmpty()) {
                        // Trường có nhưng chưa có người liên hệ nào — vẫn trả về để FE báo rõ.
                        return java.util.stream.Stream.of(new ManagedSchoolResponse(school.getId(), school.getName(),
                                school.getStatus().name(), null, null, null, false));
                    }
                    return profiles.stream().map(p -> toResponse(school, p));
                })
                .toList();
    }

    private static ManagedSchoolResponse toResponse(School school, SchoolRepresentativeProfile profile) {
        return new ManagedSchoolResponse(
                school.getId(),
                school.getName(),
                school.getStatus().name(),
                profile.getId(),
                profile.getFullName(),
                profile.getContactPhone(),
                profile.getAccount() != null);
    }

    private static void requireText(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new AppException("IAM_VALIDATION", label + " là bắt buộc", HttpStatus.BAD_REQUEST);
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
