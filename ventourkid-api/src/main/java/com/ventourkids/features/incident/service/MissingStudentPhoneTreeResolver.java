package com.ventourkids.features.incident.service;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.identity.entity.School;
import com.ventourkids.features.identity.entity.SchoolRepresentativeProfile;
import com.ventourkids.features.identity.repository.SchoolRepository;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import com.ventourkids.features.roster.entity.AccompanyingParticipantRole;
import com.ventourkids.features.roster.entity.AccompanyingRosterStatus;
import com.ventourkids.features.roster.entity.BookingRosterAccompanying;
import com.ventourkids.features.roster.repository.BookingRosterAccompanyingRepository;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Phone tree for missing-student SOP: operations must call school / group teachers.
 * In-app 30-minute escalation does not replace that tree.
 */
@Component
public class MissingStudentPhoneTreeResolver {

    private static final String REMINDER =
            "Leo thang 30 phút trên app không thay cây điện thoại. "
                    + "Bên vận hành gọi số trường và GV đoàn ngay.";

    private static final Set<AccompanyingParticipantRole> GROUP_TEACHER_ROLES = Set.of(
            AccompanyingParticipantRole.TEACHER,
            AccompanyingParticipantRole.HOMEROOM_TEACHER);

    private final OperationPlanRepository operationPlanRepository;
    private final BookingRepository bookingRepository;
    private final SchoolRepository schoolRepository;
    private final SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository;
    private final BookingRosterAccompanyingRepository accompanyingRepository;

    public MissingStudentPhoneTreeResolver(
            OperationPlanRepository operationPlanRepository,
            BookingRepository bookingRepository,
            SchoolRepository schoolRepository,
            SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository,
            BookingRosterAccompanyingRepository accompanyingRepository) {
        this.operationPlanRepository = operationPlanRepository;
        this.bookingRepository = bookingRepository;
        this.schoolRepository = schoolRepository;
        this.schoolRepresentativeProfileRepository = schoolRepresentativeProfileRepository;
        this.accompanyingRepository = accompanyingRepository;
    }

    public Map<String, Object> resolve(UUID operationPlanId) {
        Map<String, Object> tree = new LinkedHashMap<>();
        tree.put("reminder", REMINDER);
        tree.put("school", Map.of());
        tree.put("schoolRep", Map.of());
        tree.put("teachers", List.of());
        if (operationPlanId == null) {
            return tree;
        }

        OperationPlan plan = operationPlanRepository.findById(operationPlanId).orElse(null);
        if (plan == null || plan.getBookingId() == null) {
            return tree;
        }
        Booking booking = bookingRepository.findById(plan.getBookingId()).orElse(null);
        if (booking == null) {
            return tree;
        }

        if (booking.getSchoolId() != null) {
            schoolRepository.findById(booking.getSchoolId()).ifPresent(school ->
                    tree.put("school", contact(school.getName(), school.getPhone(), "Trường")));
        }
        if (booking.getSchoolRepresentativeProfileId() != null) {
            schoolRepresentativeProfileRepository.findById(booking.getSchoolRepresentativeProfileId())
                    .ifPresent(rep -> tree.put("schoolRep", contact(
                            displayName(rep),
                            rep.getContactPhone(),
                            "Đại diện trường")));
        } else if (booking.getSchoolId() != null) {
            schoolRepresentativeProfileRepository.findBySchool_Id(booking.getSchoolId()).stream()
                    .findFirst()
                    .ifPresent(rep -> tree.put("schoolRep", contact(
                            displayName(rep),
                            rep.getContactPhone(),
                            "Đại diện trường")));
        }

        List<Map<String, Object>> teachers = new ArrayList<>();
        for (BookingRosterAccompanying adult : accompanyingRepository.findByOperationPlan_Id(operationPlanId)) {
            if (adult.getRosterStatus() != AccompanyingRosterStatus.ACTIVE) {
                continue;
            }
            if (!GROUP_TEACHER_ROLES.contains(adult.getParticipantRole())) {
                continue;
            }
            teachers.add(contact(
                    adult.getFullName(),
                    firstPhone(adult.getPhone(), adult.getPhoneMasked()),
                    teacherRoleLabel(adult.getParticipantRole())));
        }
        tree.put("teachers", teachers);
        return tree;
    }

    private static Map<String, Object> contact(String name, String phone, String role) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("name", name == null ? "" : name);
        row.put("phone", phone == null ? "" : phone);
        row.put("role", role);
        return row;
    }

    private static String firstPhone(String decrypted, String masked) {
        if (looksLikePhone(decrypted)) {
            return decrypted.trim();
        }
        return masked == null ? "" : masked.trim();
    }

    private static boolean looksLikePhone(String value) {
        if (!StringUtils.hasText(value)) {
            return false;
        }
        String digits = value.replaceAll("\\D", "");
        return digits.length() >= 8 && digits.length() <= 15;
    }

    private static String displayName(SchoolRepresentativeProfile rep) {
        if (StringUtils.hasText(rep.getFullName())) {
            return rep.getFullName();
        }
        return "Đại diện trường";
    }

    private static String teacherRoleLabel(AccompanyingParticipantRole role) {
        if (role == AccompanyingParticipantRole.HOMEROOM_TEACHER) {
            return "GV chủ nhiệm";
        }
        return "GV đoàn";
    }
}
