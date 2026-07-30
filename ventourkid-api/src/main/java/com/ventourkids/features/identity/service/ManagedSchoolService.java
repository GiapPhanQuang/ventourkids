package com.ventourkids.features.identity.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.School;
import com.ventourkids.features.identity.entity.SchoolRepresentativeProfile;
import com.ventourkids.features.identity.entity.SchoolStatus;
import com.ventourkids.features.identity.repository.SchoolRepository;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import com.ventourkids.features.identity.service.SchoolDedupeService.SchoolCandidate;
import com.ventourkids.features.identity.service.SchoolDedupeService.SchoolDuplicateMatch;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Trường "managed" (ADR-ALT-01, THỬ NGHIỆM — chờ auth-dev sign-off vì ghi vào bảng của
 * Identity context): trường KHÔNG dùng hệ thống, do Sales tạo cùng người liên hệ để phục vụ
 * booking kênh OFFLINE. Người liên hệ = SchoolRepresentativeProfile với account = null.
 *
 * <p><b>Phase 3 (DEFERRED)</b> — claim/onboarding: khi trường đăng ký và admin duyệt, luồng
 * registration phải tìm profile managed trùng trường/SĐT rồi gắn {@code account_id} (không tạo
 * profile mới). Chưa implement; cho đến khi có claim, booking OFFLINE vẫn an toàn nhờ
 * {@code Booking.channel} guards (accept/reject/cancel school-web bị chặn — ADR-ALT-02).
 */
@Service
public class ManagedSchoolService {

    private final SchoolRepository schoolRepository;
    private final SchoolRepresentativeProfileRepository profileRepository;
    private final SchoolDedupeService schoolDedupeService;

    public ManagedSchoolService(SchoolRepository schoolRepository,
            SchoolRepresentativeProfileRepository profileRepository,
            SchoolDedupeService schoolDedupeService) {
        this.schoolRepository = schoolRepository;
        this.profileRepository = profileRepository;
        this.schoolDedupeService = schoolDedupeService;
    }

    public record CreateManagedSchoolRequest(String name, String addressLine, String phone, String email,
            Double latitude, Double longitude,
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

        SchoolCandidate candidate = new SchoolCandidate(
                req.name(), req.addressLine(), req.phone(), req.latitude(), req.longitude());
        List<SchoolDuplicateMatch> matches = schoolDedupeService.findMatches(candidate);
        SchoolDuplicateMatch hard = matches.stream()
                .filter(m -> SchoolDedupeService.STRENGTH_HARD.equals(m.matchStrength()))
                .findFirst()
                .orElse(null);
        if (hard != null) {
            throw new AppException(
                    "IAM_SCHOOL_DUPLICATE",
                    "Trường \"" + hard.name() + "\" đã tồn tại — hãy chọn trường có sẵn thay vì tạo mới.",
                    HttpStatus.CONFLICT,
                    schoolDedupeService.toDetails(hard, matches));
        }

        School school = new School();
        school.setName(req.name().trim());
        school.setAddressLine(req.addressLine().trim());
        school.setPhone(req.phone().trim());
        school.setEmail(blankToNull(req.email()));
        school.setLatitude(req.latitude());
        school.setLongitude(req.longitude());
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

        return toResponse(school, profile);
    }

    @Transactional(readOnly = true)
    public List<SchoolDuplicateMatch> checkDuplicates(SchoolCandidate candidate) {
        return schoolDedupeService.findMatches(candidate);
    }

    /** Tìm trường theo tên (mọi status) kèm danh sách người liên hệ — màn chọn-trước-tạo-sau. */
    @Transactional(readOnly = true)
    public List<ManagedSchoolResponse> search(String query) {
        String q = query == null ? "" : query.trim();
        if (q.isEmpty()) {
            return List.of();
        }
        return schoolRepository.findTop20ByNameUnaccent("%" + q.toLowerCase() + "%").stream()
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
