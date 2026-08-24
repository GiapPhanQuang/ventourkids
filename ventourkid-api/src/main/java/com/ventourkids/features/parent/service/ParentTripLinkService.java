package com.ventourkids.features.parent.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.util.HashUtils;
import com.ventourkids.features.identity.config.AuthProperties;
import com.ventourkids.features.parent.dto.ParentTripLinkActivityResponse;
import com.ventourkids.features.parent.dto.ParentTripLinkOtpResponse;
import com.ventourkids.features.parent.dto.ParentTripLinkStudentRequest;
import com.ventourkids.features.parent.dto.ParentTripLinkVerifyResponse;
import com.ventourkids.features.parent.dto.ParentTourPackagePreviewResponse;
import com.ventourkids.features.roster.service.AesStringConverter;
import com.ventourkids.features.roster.service.RosterEncryptionException;
import com.ventourkids.features.roster.service.StudentIdentityService;
import com.ventourkids.integration.email.EmailClient;
import com.ventourkids.integration.map4d.Map4dClient;
import com.ventourkids.integration.map4d.Map4dRouteResponse;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.sql.Timestamp;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class ParentTripLinkService {
    private static final String OTP_PREFIX = "parent-trip-link:otp:";
    private static final String ATTEMPT_PREFIX = "parent-trip-link:attempt:";
    private static final String COOLDOWN_PREFIX = "parent-trip-link:cooldown:";
    private static final String CONSENT_OTP_PREFIX = "parent-trip-consent:otp:";
    private static final String CONSENT_ATTEMPT_PREFIX = "parent-trip-consent:attempt:";
    private static final String CONSENT_COOLDOWN_PREFIX = "parent-trip-consent:cooldown:";

    private final JdbcTemplate jdbcTemplate;
    private final StringRedisTemplate redisTemplate;
    private final AuthProperties authProperties;
    private final StudentIdentityService studentIdentityService;
    private final EmailClient emailClient;
    private final Map4dClient map4dClient;
    private final TripLinkExpiryPolicy tripLinkExpiryPolicy;
    private final AesStringConverter aesStringConverter = new AesStringConverter();
    private final SecureRandom secureRandom = new SecureRandom();

    public ParentTripLinkService(
            JdbcTemplate jdbcTemplate,
            StringRedisTemplate redisTemplate,
            AuthProperties authProperties,
            StudentIdentityService studentIdentityService,
            EmailClient emailClient,
            Map4dClient map4dClient,
            TripLinkExpiryPolicy tripLinkExpiryPolicy) {
        this.jdbcTemplate = jdbcTemplate;
        this.redisTemplate = redisTemplate;
        this.authProperties = authProperties;
        this.studentIdentityService = studentIdentityService;
        this.emailClient = emailClient;
        this.map4dClient = map4dClient;
        this.tripLinkExpiryPolicy = tripLinkExpiryPolicy;
    }

    @Transactional(readOnly = true)
    public List<ParentTripLinkActivityResponse> listPendingActivities(UUID parentAccountId) {
        ParentContext parent = parentContext(parentAccountId, true);
        String emailMasked = maskEmail(parent.email());
        return jdbcTemplate.query("""
                SELECT op.id AS operation_plan_id,
                       b.id AS booking_id,
                       sch.name AS school_name,
                       COALESCE(tp.name, 'Hoạt động trải nghiệm') AS tour_name,
                       b.desired_tour_date AS tour_date,
                       MIN(brs.parent_phone_masked) AS parent_phone_masked,
                       COUNT(DISTINCT brs.id) AS pending_student_count,
                       CASE WHEN b.desired_tour_date < ? THEN false ELSE true END AS link_allowed,
                       CASE WHEN b.desired_tour_date < ? THEN 'TOUR_DATE_PASSED' ELSE NULL END AS blocking_reason
                FROM booking_roster_students brs
                JOIN schools sch ON sch.id = brs.school_id
                JOIN operation_plans op ON op.id = brs.operation_plan_id
                JOIN bookings b ON b.id = op.booking_id
                LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                LEFT JOIN parent_links ptl
                       ON ptl.parent_profile_id = ?
                      AND ptl.operation_plan_id = op.id
                   AND ptl.roster_student_id = brs.id
                   AND ptl.status = 'ACTIVE'
                   AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                WHERE brs.parent_email_hash = ?
                  AND ptl.id IS NULL
                  AND brs.roster_status = 'ACTIVE'
                  AND brs.anonymized_at IS NULL
                  AND b.status IN ('CONFIRMED', 'ONGOING', 'COMPLETED')
                  AND op.status NOT IN ('COMPLETED', 'CANCELLED')
                GROUP BY op.id, b.id, sch.name, tp.name, b.desired_tour_date
                ORDER BY b.desired_tour_date ASC, MAX(brs.updated_at) DESC NULLS LAST
                LIMIT 50
                """,
                (rs, rowNum) -> new ParentTripLinkActivityResponse(
                        rs.getObject("operation_plan_id", UUID.class),
                        rs.getObject("booking_id", UUID.class),
                        rs.getString("school_name"),
                        rs.getString("tour_name"),
                        rs.getDate("tour_date") == null ? null : rs.getDate("tour_date").toLocalDate(),
                        emailMasked,
                        rs.getLong("pending_student_count"),
                        rs.getBoolean("link_allowed"),
                        rs.getString("blocking_reason")),
                java.sql.Date.valueOf(LocalDate.now(TripLinkExpiryPolicy.VIETNAM_ZONE)),
                java.sql.Date.valueOf(LocalDate.now(TripLinkExpiryPolicy.VIETNAM_ZONE)),
                parent.profileId(),
                parent.emailHash());
    }

    @Transactional(readOnly = true)
    public ParentTourPackagePreviewResponse getPendingTourPackage(UUID parentAccountId, UUID operationPlanId) {
        ParentContext parent = parentContext(parentAccountId, true);
        OperationPlanScope scope = findOperationPlanScope(parent, operationPlanId);
        requireLinkAllowed(scope.tourDate());
        List<ParentTourPackageRow> packages = jdbcTemplate.query("""
                SELECT b.tour_package_id, COALESCE(tp.name, 'Hoạt động trải nghiệm') AS tour_name
                FROM bookings b
                LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                WHERE b.id = ?
                """,
                (rs, rowNum) -> new ParentTourPackageRow(
                        rs.getObject("tour_package_id", UUID.class), rs.getString("tour_name")),
                scope.bookingId());
        if (packages.isEmpty() || packages.get(0).tourPackageId() == null) {
            List<Map4dRouteResponse.Stop> schoolOnlyStops = schoolStop(scope)
                    .map(List::of)
                    .orElseGet(List::of);
            return new ParentTourPackagePreviewResponse(null, "Hoạt động trải nghiệm", List.of(),
                    new Map4dRouteResponse(schoolOnlyStops, List.of()));
        }

        ParentTourPackageRow tourPackage = packages.get(0);
        List<ParentTourPackagePreviewResponse.Destination> destinations = jdbcTemplate.query("""
                SELECT d.destination_name AS name, d.latitude, d.longitude
                FROM tour_package_itinerary_item item
                JOIN activity_templates activity ON activity.id = item.activity_id
                JOIN destinations d ON d.id = activity.destination_id
                WHERE item.tour_package_id = ?
                  AND d.latitude IS NOT NULL
                  AND d.longitude IS NOT NULL
                GROUP BY d.id, d.destination_name, d.latitude, d.longitude
                ORDER BY MIN(item.sort_order) ASC, MIN(item.day_no) ASC, MIN(item.time_of_day) ASC
                """,
                (rs, rowNum) -> new ParentTourPackagePreviewResponse.Destination(
                        rs.getString("name"), rs.getDouble("latitude"), rs.getDouble("longitude")),
                tourPackage.tourPackageId());
        List<Map4dRouteResponse.Stop> destinationStops = destinations.stream()
                .map(destination -> new Map4dRouteResponse.Stop(
                        destination.name(), destination.latitude(), destination.longitude()))
                .toList();
        List<Map4dRouteResponse.Stop> stops = new ArrayList<>();
        schoolStop(scope).ifPresent(stops::add);
        stops.addAll(destinationStops);
        return new ParentTourPackagePreviewResponse(
                tourPackage.tourPackageId(), tourPackage.tourName(), destinations, map4dClient.route(stops));
    }

    @Transactional(readOnly = true)
    public ParentTripLinkOtpResponse sendOtp(UUID parentAccountId, UUID operationPlanId, ParentTripLinkStudentRequest request) {
        ParentContext parent = parentContext(parentAccountId, true);
        CandidateRow candidate = requireCandidateByIdentity(parent, operationPlanId, request);

        return sendOtp(parent, candidate);
    }

    /** Sends a second-factor code for a consent decision. This is deliberately
     * separate from the code used to create a trip link, so a consumed linking
     * code cannot be replayed to change privacy choices. */
    @Transactional(readOnly = true)
    public ParentTripLinkOtpResponse sendConsentOtp(UUID parentAccountId, UUID operationPlanId, UUID rosterStudentId) {
        ParentContext parent = parentContext(parentAccountId, true);
        assertActiveLink(parent.profileId(), operationPlanId, rosterStudentId);
        String key = otpKey(parent.profileId(), rosterStudentId) + ":" + operationPlanId;
        if (Boolean.TRUE.equals(redisTemplate.hasKey(CONSENT_COOLDOWN_PREFIX + key))) {
            throw new AppException("PAR_CONSENT_OTP_RESEND_TOO_SOON", "OTP resend cooldown is active", HttpStatus.TOO_MANY_REQUESTS);
        }
        if (!StringUtils.hasText(parent.email())) {
            throw new AppException("PAR_CONSENT_PARENT_EMAIL_MISSING", "Parent email is missing", HttpStatus.BAD_REQUEST);
        }
        String otp = generateOtp(authProperties.otp().length());
        Duration ttl = Duration.ofSeconds(authProperties.otp().ttlSeconds());
        redisTemplate.opsForValue().set(CONSENT_OTP_PREFIX + key, hashOtp("consent:" + key, otp), ttl);
        redisTemplate.delete(CONSENT_ATTEMPT_PREFIX + key);
        redisTemplate.opsForValue().set(CONSENT_COOLDOWN_PREFIX + key, "locked",
                Duration.ofSeconds(authProperties.otp().resendCooldownSeconds()));
        emailClient.sendOtp(parent.email(), otp);
        return new ParentTripLinkOtpResponse(rosterStudentId, maskEmail(parent.email()), ttl.toSeconds());
    }

    @Transactional
    public void verifyConsentOtp(UUID parentAccountId, UUID operationPlanId, UUID rosterStudentId, String otpCode) {
        ParentContext parent = parentContext(parentAccountId, true);
        assertActiveLink(parent.profileId(), operationPlanId, rosterStudentId);
        String key = otpKey(parent.profileId(), rosterStudentId) + ":" + operationPlanId;
        String storedHash = redisTemplate.opsForValue().get(CONSENT_OTP_PREFIX + key);
        if (storedHash == null) {
            throw new AppException("PAR_CONSENT_OTP_EXPIRED", "Consent OTP expired", HttpStatus.BAD_REQUEST);
        }
        if (!storedHash.equals(hashOtp("consent:" + key, otpCode))) {
            Long attempts = redisTemplate.opsForValue().increment(CONSENT_ATTEMPT_PREFIX + key);
            redisTemplate.expire(CONSENT_ATTEMPT_PREFIX + key, Duration.ofSeconds(authProperties.otp().ttlSeconds()));
            if (attempts != null && attempts >= authProperties.otp().maxAttempts()) {
                clearConsentOtp(key);
                throw new AppException("PAR_CONSENT_OTP_LOCKED", "Too many consent OTP attempts", HttpStatus.TOO_MANY_REQUESTS);
            }
            throw new AppException("PAR_CONSENT_OTP_INVALID", "Consent OTP is incorrect", HttpStatus.BAD_REQUEST);
        }
        Boolean consumed = redisTemplate.delete(CONSENT_OTP_PREFIX + key);
        redisTemplate.delete(CONSENT_ATTEMPT_PREFIX + key);
        if (!Boolean.TRUE.equals(consumed)) {
            throw new AppException("PAR_CONSENT_OTP_EXPIRED", "Consent OTP expired", HttpStatus.BAD_REQUEST);
        }
    }

    private ParentTripLinkOtpResponse sendOtp(ParentContext parent, CandidateRow candidate) {
        UUID rosterStudentId = candidate.rosterStudentId();
        String key = otpKey(parent.profileId(), rosterStudentId);
        if (Boolean.TRUE.equals(redisTemplate.hasKey(COOLDOWN_PREFIX + key))) {
            throw new AppException("PAR_TRIP_OTP_RESEND_TOO_SOON", "OTP resend cooldown is active", HttpStatus.TOO_MANY_REQUESTS);
        }

        if (!StringUtils.hasText(parent.email())) {
            throw new AppException("PAR_TRIP_PARENT_EMAIL_MISSING", "Parent email is missing", HttpStatus.BAD_REQUEST);
        }

        String otp = generateOtp(authProperties.otp().length());
        Duration ttl = Duration.ofSeconds(authProperties.otp().ttlSeconds());
        redisTemplate.opsForValue().set(OTP_PREFIX + key, hashOtp(key, otp), ttl);
        redisTemplate.delete(ATTEMPT_PREFIX + key);
        redisTemplate.opsForValue().set(
                COOLDOWN_PREFIX + key,
                "locked",
                Duration.ofSeconds(authProperties.otp().resendCooldownSeconds()));
        emailClient.sendOtp(parent.email(), otp);

        return new ParentTripLinkOtpResponse(rosterStudentId, maskEmail(parent.email()), ttl.toSeconds());
    }

    private String rosterParentPhoneOrAccountPhone(ParentContext parent, CandidateRow candidate) {
        if (!StringUtils.hasText(candidate.parentPhoneEncrypted())) {
            return parent.phoneNumber();
        }
        try {
            String parentPhone = aesStringConverter.convertToEntityAttribute(candidate.parentPhoneEncrypted());
            return StringUtils.hasText(parentPhone) ? parentPhone : parent.phoneNumber();
        } catch (RosterEncryptionException exception) {
            return parent.phoneNumber();
        }
    }

    @Transactional
    public ParentTripLinkVerifyResponse verifyOtp(UUID parentAccountId, UUID rosterStudentId, String otpCode) {
        ParentContext parent = parentContext(parentAccountId, true);
        CandidateRow candidate = requireCandidate(parent, rosterStudentId);
        String key = otpKey(parent.profileId(), rosterStudentId);
        String storedHash = redisTemplate.opsForValue().get(OTP_PREFIX + key);
        if (storedHash == null) {
            throw new AppException("PAR_TRIP_OTP_EXPIRED", "OTP expired", HttpStatus.BAD_REQUEST);
        }
        if (!storedHash.equals(hashOtp(key, otpCode))) {
            Long attempts = redisTemplate.opsForValue().increment(ATTEMPT_PREFIX + key);
            redisTemplate.expire(ATTEMPT_PREFIX + key, Duration.ofSeconds(authProperties.otp().ttlSeconds()));
            if (attempts != null && attempts >= authProperties.otp().maxAttempts()) {
                clearOtp(key);
                throw new AppException("PAR_TRIP_OTP_LOCKED", "Too many OTP attempts", HttpStatus.TOO_MANY_REQUESTS);
            }
            throw new AppException("PAR_TRIP_OTP_INVALID", "OTP is incorrect", HttpStatus.BAD_REQUEST);
        }

        // Consume OTP before upsert so a concurrent verifier cannot reuse the same code.
        Boolean consumed = redisTemplate.delete(OTP_PREFIX + key);
        redisTemplate.delete(ATTEMPT_PREFIX + key);
        if (!Boolean.TRUE.equals(consumed)) {
            throw new AppException("PAR_TRIP_OTP_EXPIRED", "OTP expired", HttpStatus.BAD_REQUEST);
        }

        UUID linkId = findExistingLink(parent.profileId(), candidate.operationPlanId(), rosterStudentId)
                .orElseGet(UUID::randomUUID);
        Instant expiresAt = tripLinkExpiryPolicy.expiresAt(candidate.tourDate());
        Timestamp expiresAtTimestamp = Timestamp.from(expiresAt);
        int updated = jdbcTemplate.update("""
                UPDATE parent_links
                SET status = 'ACTIVE',
                    contact_phone = ?,
                    expires_at = ?,
                    revoked_at = NULL,
                    updated_at = now()
                WHERE id = ?
                """,
                candidate.parentPhoneMasked(),
                expiresAtTimestamp,
                linkId);
        if (updated == 0) {
            try {
                jdbcTemplate.update("""
                        INSERT INTO parent_links
                            (id, parent_profile_id, operation_plan_id, roster_student_id, status, link_type,
                             contact_phone, linked_at, expires_at, created_at, updated_at)
                        VALUES (?, ?, ?, ?, 'ACTIVE', 'TRIP', ?, now(), ?, now(), now())
                        """,
                        linkId,
                        parent.profileId(),
                        candidate.operationPlanId(),
                        rosterStudentId,
                        candidate.parentPhoneMasked(),
                        expiresAtTimestamp);
            } catch (org.springframework.dao.DuplicateKeyException duplicate) {
                jdbcTemplate.update("""
                        UPDATE parent_links
                        SET status = 'ACTIVE',
                            contact_phone = ?,
                            expires_at = ?,
                            revoked_at = NULL,
                            updated_at = now()
                        WHERE parent_profile_id = ?
                          AND operation_plan_id = ?
                          AND roster_student_id = ?
                          AND link_type = 'TRIP'
                          AND status = 'ACTIVE'
                        """,
                        candidate.parentPhoneMasked(),
                        expiresAtTimestamp,
                        parent.profileId(),
                        candidate.operationPlanId(),
                        rosterStudentId);
                linkId = findExistingLink(parent.profileId(), candidate.operationPlanId(), rosterStudentId)
                        .orElse(linkId);
            }
        }
        return new ParentTripLinkVerifyResponse(
                linkId,
                candidate.bookingId(),
                rosterStudentId,
                "ACTIVE",
                expiresAt);
    }

    private CandidateRow requireCandidate(ParentContext parent, UUID rosterStudentId) {
        List<CandidateRow> rows = jdbcTemplate.query("""
                SELECT brs.id AS roster_student_id,
                       op.id AS operation_plan_id,
                       b.id AS booking_id,
                       b.desired_tour_date AS tour_date,
                       brs.parent_phone_encrypted,
                       brs.parent_phone_masked,
                       CASE
                           WHEN ptl.id IS NOT NULL THEN 'LINKED'
                           ELSE 'NOT_LINKED'
                       END AS link_status
                FROM booking_roster_students brs
                JOIN operation_plans op ON op.id = brs.operation_plan_id
                JOIN bookings b ON b.id = op.booking_id
                LEFT JOIN parent_links ptl
                       ON ptl.parent_profile_id = ?
                      AND ptl.operation_plan_id = op.id
                      AND ptl.roster_student_id = brs.id
                      AND ptl.status = 'ACTIVE'
                      AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                WHERE brs.id = ?
                  AND brs.parent_email_hash = ?
                  AND brs.roster_status = 'ACTIVE'
                  AND brs.anonymized_at IS NULL
                  AND b.status IN ('CONFIRMED', 'ONGOING', 'COMPLETED')
                  AND op.status NOT IN ('COMPLETED', 'CANCELLED')
                ORDER BY b.desired_tour_date ASC, brs.updated_at DESC NULLS LAST
                LIMIT 1
                """,
                (rs, rowNum) -> new CandidateRow(
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getObject("operation_plan_id", UUID.class),
                        rs.getObject("booking_id", UUID.class),
                        rs.getDate("tour_date") == null ? null : rs.getDate("tour_date").toLocalDate(),
                        rs.getString("parent_phone_encrypted"),
                        rs.getString("parent_phone_masked"),
                        rs.getString("link_status")),
                parent.profileId(),
                rosterStudentId,
                parent.emailHash());
        if (rows.isEmpty()) {
            throw new AppException("PAR_TRIP_CANDIDATE_NOT_FOUND", "No pending trip candidate matches this parent email", HttpStatus.FORBIDDEN);
        }
        CandidateRow candidate = rows.get(0);
        requireLinkAllowed(candidate.tourDate());
        return candidate;
    }

    private CandidateRow requireCandidateByIdentity(ParentContext parent, UUID operationPlanId, ParentTripLinkStudentRequest request) {
        if (request == null) {
            throw new AppException("PAR_TRIP_STUDENT_REQUIRED", "Student identity information is required", HttpStatus.BAD_REQUEST);
        }

        String identityNumber = request.identityNumber();
        boolean useIdentityNumber = StringUtils.hasText(identityNumber);
        String identityNumberHash = null;
        String fallbackKeyHash = null;

        if (useIdentityNumber) {
            UUID schoolId = findOperationPlanSchool(parent, operationPlanId);
            identityNumberHash = studentIdentityService.identityNumberHash(schoolId, identityNumber);
            fallbackKeyHash = "__NO_FALLBACK_MATCH__";
        } else {
            identityNumberHash = "__NO_IDENTITY_MATCH__";
            fallbackKeyHash = studentIdentityService.fallbackKeyHash(
                    operationPlanId,
                    request.fullName(),
                    request.dateOfBirth(),
                    parent.email());
            if (!StringUtils.hasText(fallbackKeyHash)) {
                throw new AppException("PAR_TRIP_FALLBACK_REQUIRED", "Student full name and date of birth are required when identity number is missing", HttpStatus.BAD_REQUEST);
            }
        }

        List<CandidateRow> rows = jdbcTemplate.query("""
                SELECT brs.id AS roster_student_id,
                       op.id AS operation_plan_id,
                       b.id AS booking_id,
                       b.desired_tour_date AS tour_date,
                       brs.parent_phone_encrypted,
                       brs.parent_phone_masked,
                       CASE
                           WHEN ptl.id IS NOT NULL THEN 'LINKED'
                           ELSE 'NOT_LINKED'
                       END AS link_status
                FROM booking_roster_students brs
                JOIN operation_plans op ON op.id = brs.operation_plan_id
                JOIN bookings b ON b.id = op.booking_id
                LEFT JOIN parent_links ptl
                       ON ptl.parent_profile_id = ?
                      AND ptl.operation_plan_id = op.id
                      AND ptl.roster_student_id = brs.id
                      AND ptl.status = 'ACTIVE'
                      AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                WHERE op.id = ?
                  AND brs.parent_email_hash = ?
                  AND brs.roster_status = 'ACTIVE'
                  AND brs.anonymized_at IS NULL
                  AND b.status IN ('CONFIRMED', 'ONGOING', 'COMPLETED')
                  AND op.status NOT IN ('COMPLETED', 'CANCELLED')
                  AND (brs.identity_number_hash = ? OR brs.fallback_key_hash = ?)
                ORDER BY b.desired_tour_date ASC, brs.updated_at DESC NULLS LAST
                LIMIT 1
                """,
                (rs, rowNum) -> new CandidateRow(
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getObject("operation_plan_id", UUID.class),
                        rs.getObject("booking_id", UUID.class),
                        rs.getDate("tour_date") == null ? null : rs.getDate("tour_date").toLocalDate(),
                        rs.getString("parent_phone_encrypted"),
                        rs.getString("parent_phone_masked"),
                        rs.getString("link_status")),
                parent.profileId(),
                operationPlanId,
                parent.emailHash(),
                identityNumberHash,
                fallbackKeyHash);
        if (rows.isEmpty()) {
            throw new AppException("PAR_TRIP_STUDENT_NOT_FOUND", "Không tìm thấy học sinh nào trong hoạt động này khớp với thông tin định danh bạn cung cấp", HttpStatus.FORBIDDEN);
        }
        CandidateRow candidate = rows.get(0);
        requireLinkAllowed(candidate.tourDate());
        if ("LINKED".equals(candidate.linkStatus())) {
            throw new AppException("PAR_TRIP_ALREADY_LINKED", "Trip is already linked", HttpStatus.CONFLICT);
        }
        return candidate;
    }

    private UUID findOperationPlanSchool(ParentContext parent, UUID operationPlanId) {
        return findOperationPlanScope(parent, operationPlanId).schoolId();
    }

    private OperationPlanScope findOperationPlanScope(ParentContext parent, UUID operationPlanId) {
        List<OperationPlanScope> rows = jdbcTemplate.query("""
                SELECT b.id AS booking_id,
                       brs.school_id,
                       sch.name AS school_name,
                       sch.address_line AS school_address,
                       b.desired_tour_date AS tour_date
                FROM operation_plans op
                JOIN bookings b ON b.id = op.booking_id
                JOIN booking_roster_students brs ON brs.operation_plan_id = op.id
                JOIN schools sch ON sch.id = brs.school_id
                LEFT JOIN parent_links ptl
                       ON ptl.parent_profile_id = ?
                      AND ptl.operation_plan_id = op.id
                      AND ptl.roster_student_id = brs.id
                      AND ptl.status = 'ACTIVE'
                      AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                WHERE op.id = ?
                  AND brs.parent_email_hash = ?
                  AND ptl.id IS NULL
                  AND brs.roster_status = 'ACTIVE'
                  AND brs.anonymized_at IS NULL
                  AND b.status IN ('CONFIRMED', 'ONGOING', 'COMPLETED')
                  AND op.status NOT IN ('COMPLETED', 'CANCELLED')
                ORDER BY brs.updated_at DESC NULLS LAST
                LIMIT 1
                """,
                (rs, rowNum) -> new OperationPlanScope(
                        rs.getObject("booking_id", UUID.class),
                        rs.getObject("school_id", UUID.class),
                        rs.getString("school_name"),
                        rs.getString("school_address"),
                        rs.getDate("tour_date") == null ? null : rs.getDate("tour_date").toLocalDate()),
                parent.profileId(),
                operationPlanId,
                parent.emailHash());
        if (rows.isEmpty()) {
            throw new AppException("PAR_TRIP_ACTIVITY_NOT_FOUND", "No pending activity matches this parent email", HttpStatus.FORBIDDEN);
        }
        return rows.get(0);
    }

    private Optional<Map4dRouteResponse.Stop> schoolStop(OperationPlanScope scope) {
        String address = scope.schoolAddress();
        if (!StringUtils.hasText(address)) {
            return Optional.empty();
        }
        String name = StringUtils.hasText(scope.schoolName()) ? "Trường " + scope.schoolName().trim() : "Trường học";
        String query = StringUtils.hasText(scope.schoolName())
                ? scope.schoolName().trim() + ", " + address.trim()
                : address.trim();
        try {
            return map4dClient.geocodeStop(name, query);
        } catch (AppException exception) {
            return Optional.empty();
        }
    }

    private ParentContext parentContext(UUID accountId, boolean requireEmailHash) {
        try {
            ParentContext parent = jdbcTemplate.queryForObject("""
                    SELECT pp.id AS parent_profile_id,
                           a.phone_number, a.email
                    FROM user_profiles pp
                    JOIN accounts a ON a.id = pp.account_id
                    WHERE pp.account_id = ? AND pp.role_type = 'PARENT'
                    """,
                    (rs, rowNum) -> {
                        String phoneNumber = rs.getString("phone_number");
                        String email = rs.getString("email");
                        return new ParentContext(
                                accountId,
                                rs.getObject("parent_profile_id", UUID.class),
                                phoneNumber,
                                email,
                                studentIdentityService.emailLookupHash(email));
                    },
                    accountId);
            if (parent == null || (requireEmailHash && !StringUtils.hasText(parent.emailHash()))) {
                throw new AppException("PAR-013", "Parent account email is required for trip linking", HttpStatus.FORBIDDEN);
            }
            return parent;
        } catch (EmptyResultDataAccessException exception) {
            throw new AppException("PAR-014", "Parent profile not found for account", HttpStatus.FORBIDDEN);
        }
    }

    private Optional<UUID> findExistingLink(UUID parentProfileId, UUID operationPlanId, UUID rosterStudentId) {
        List<UUID> rows = jdbcTemplate.query("""
                SELECT id
                FROM parent_links
                WHERE parent_profile_id = ?
                  AND operation_plan_id = ?
                  AND roster_student_id = ?
                ORDER BY CASE WHEN status = 'ACTIVE' THEN 0 ELSE 1 END, updated_at DESC NULLS LAST
                LIMIT 1
                """,
                (rs, rowNum) -> rs.getObject("id", UUID.class),
                parentProfileId,
                operationPlanId,
                rosterStudentId);
        return rows.stream().findFirst();
    }

    /** Reject new links for activities whose planned Vietnam date has passed. */
    private void requireLinkAllowed(LocalDate tourDate) {
        if (tourDate != null && tourDate.isBefore(LocalDate.now(TripLinkExpiryPolicy.VIETNAM_ZONE))) {
            throw new AppException("PAR_TRIP_ACTIVITY_PASSED",
                    "This activity has passed its planned date and cannot accept new parent links",
                    HttpStatus.CONFLICT);
        }
    }

    private String otpKey(UUID parentProfileId, UUID rosterStudentId) {
        return parentProfileId + ":" + rosterStudentId;
    }

    private String generateOtp(int length) {
        int bound = (int) Math.pow(10, length);
        int floor = bound / 10;
        return String.valueOf(floor + secureRandom.nextInt(bound - floor));
    }

    private String hashOtp(String key, String otpCode) {
        return HashUtils.sha256(key + ":" + otpCode);
    }

    private void clearOtp(String key) {
        redisTemplate.delete(OTP_PREFIX + key);
        redisTemplate.delete(ATTEMPT_PREFIX + key);
    }

    private void clearConsentOtp(String key) {
        redisTemplate.delete(CONSENT_OTP_PREFIX + key);
        redisTemplate.delete(CONSENT_ATTEMPT_PREFIX + key);
    }

    private void assertActiveLink(UUID parentProfileId, UUID operationPlanId, UUID rosterStudentId) {
        Boolean active = jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM parent_links
                    WHERE parent_profile_id = ? AND operation_plan_id = ? AND roster_student_id = ?
                      AND link_type = 'TRIP' AND status = 'ACTIVE'
                      AND (expires_at IS NULL OR expires_at > now())
                )
                """, Boolean.class, parentProfileId, operationPlanId, rosterStudentId);
        if (!Boolean.TRUE.equals(active)) {
            throw new AppException("PAR_CONSENT_LINK_REQUIRED", "An active trip link is required", HttpStatus.FORBIDDEN);
        }
    }

    private String maskEmail(String email) {
        if (!StringUtils.hasText(email) || !email.contains("@")) return "***";
        String[] parts = email.split("@", 2);
        return parts[0].length() <= 2 ? "***@" + parts[1] : parts[0].substring(0, 2) + "***@" + parts[1];
    }

    private record ParentContext(UUID accountId, UUID profileId, String phoneNumber, String email, String emailHash) {
    }

    private record ParentTourPackageRow(UUID tourPackageId, String tourName) {
    }

    private record CandidateRow(
            UUID rosterStudentId,
            UUID operationPlanId,
            UUID bookingId,
            LocalDate tourDate,
            String parentPhoneEncrypted,
            String parentPhoneMasked,
            String linkStatus) {
    }

    private record OperationPlanScope(
            UUID bookingId, UUID schoolId, String schoolName, String schoolAddress, LocalDate tourDate) {
    }
}
