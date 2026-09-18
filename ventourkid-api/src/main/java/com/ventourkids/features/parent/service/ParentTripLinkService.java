package com.ventourkids.features.parent.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.util.HashUtils;
import com.ventourkids.features.identity.config.AuthProperties;
import com.ventourkids.features.parent.dto.ParentTripLinkActivityResponse;
import com.ventourkids.features.parent.dto.ParentTripLinkOtpResponse;
import com.ventourkids.features.parent.dto.ParentTripLinkStudentRequest;
import com.ventourkids.features.parent.dto.ParentTripLinkVerifyResponse;
import com.ventourkids.features.parent.dto.ParentTourPackagePreviewResponse;
import com.ventourkids.features.parent.repository.ParentTripLinkJdbcRepository;
import com.ventourkids.features.roster.service.AesStringConverter;
import com.ventourkids.features.roster.service.RosterEncryptionException;
import com.ventourkids.features.roster.service.StudentIdentityService;
import com.ventourkids.integration.email.EmailClient;
import com.ventourkids.integration.map4d.Map4dClient;
import com.ventourkids.integration.map4d.Map4dRouteResponse;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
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

    private final ParentTripLinkJdbcRepository parentTripLinkJdbcRepository;
    private final StringRedisTemplate redisTemplate;
    private final AuthProperties authProperties;
    private final StudentIdentityService studentIdentityService;
    private final EmailClient emailClient;
    private final Map4dClient map4dClient;
    private final TripLinkExpiryPolicy tripLinkExpiryPolicy;
    private final AesStringConverter aesStringConverter = new AesStringConverter();
    private final SecureRandom secureRandom = new SecureRandom();

    public ParentTripLinkService(
            ParentTripLinkJdbcRepository parentTripLinkJdbcRepository,
            StringRedisTemplate redisTemplate,
            AuthProperties authProperties,
            StudentIdentityService studentIdentityService,
            EmailClient emailClient,
            Map4dClient map4dClient,
            TripLinkExpiryPolicy tripLinkExpiryPolicy) {
        this.parentTripLinkJdbcRepository = parentTripLinkJdbcRepository;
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
        java.sql.Date today = java.sql.Date.valueOf(LocalDate.now(TripLinkExpiryPolicy.VIETNAM_ZONE));
        return parentTripLinkJdbcRepository.findPendingActivities(parent.profileId(), parent.emailHash(), today)
                .stream()
                .map(row -> new ParentTripLinkActivityResponse(
                        row.operationPlanId(),
                        row.bookingId(),
                        row.schoolName(),
                        row.tourName(),
                        row.tourDate(),
                        emailMasked,
                        row.pendingStudentCount(),
                        row.linkAllowed(),
                        row.blockingReason()))
                .toList();
    }

    @Transactional(readOnly = true)
    public ParentTourPackagePreviewResponse getPendingTourPackage(UUID parentAccountId, UUID operationPlanId) {
        ParentContext parent = parentContext(parentAccountId, true);
        OperationPlanScope scope = findOperationPlanScope(parent, operationPlanId);
        requireLinkAllowed(scope.tourDate());
        List<ParentTripLinkJdbcRepository.TourPackageRow> packages =
                parentTripLinkJdbcRepository.findTourPackageForBooking(scope.bookingId());
        if (packages.isEmpty() || packages.get(0).tourPackageId() == null) {
            List<Map4dRouteResponse.Stop> schoolOnlyStops = schoolStop(scope)
                    .map(List::of)
                    .orElseGet(List::of);
            return new ParentTourPackagePreviewResponse(null, "Hoạt động trải nghiệm", List.of(),
                    new Map4dRouteResponse(schoolOnlyStops, List.of()));
        }

        ParentTripLinkJdbcRepository.TourPackageRow tourPackage = packages.get(0);
        List<ParentTripLinkJdbcRepository.DestinationRow> destinationRows =
                parentTripLinkJdbcRepository.findDestinationsForTourPackage(tourPackage.tourPackageId());
        List<ParentTourPackagePreviewResponse.Destination> destinations = destinationRows.stream()
                .map(row -> new ParentTourPackagePreviewResponse.Destination(
                        row.name(), row.latitude(), row.longitude()))
                .toList();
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
        int updated = parentTripLinkJdbcRepository.updateParentLink(linkId, candidate.parentPhoneMasked(), expiresAtTimestamp);
        if (updated == 0) {
            try {
                parentTripLinkJdbcRepository.insertParentLink(
                        linkId,
                        parent.profileId(),
                        candidate.operationPlanId(),
                        rosterStudentId,
                        candidate.parentPhoneMasked(),
                        expiresAtTimestamp);
            } catch (org.springframework.dao.DuplicateKeyException duplicate) {
                parentTripLinkJdbcRepository.updateParentLinkByComposite(
                        parent.profileId(),
                        candidate.operationPlanId(),
                        rosterStudentId,
                        candidate.parentPhoneMasked(),
                        expiresAtTimestamp);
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
        ParentTripLinkJdbcRepository.CandidateRow row = parentTripLinkJdbcRepository
                .findCandidateByRosterStudent(parent.profileId(), rosterStudentId, parent.emailHash())
                .orElseThrow(() -> new AppException("PAR_TRIP_CANDIDATE_NOT_FOUND",
                        "No pending trip candidate matches this parent email", HttpStatus.FORBIDDEN));
        CandidateRow candidate = new CandidateRow(
                row.rosterStudentId(), row.operationPlanId(), row.bookingId(),
                row.tourDate(), row.parentPhoneEncrypted(), row.parentPhoneMasked(), row.linkStatus());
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

        ParentTripLinkJdbcRepository.CandidateRow row = parentTripLinkJdbcRepository
                .findCandidateByIdentity(parent.profileId(), operationPlanId, parent.emailHash(),
                        identityNumberHash, fallbackKeyHash)
                .orElseThrow(() -> new AppException("PAR_TRIP_STUDENT_NOT_FOUND",
                        "Không tìm thấy học sinh nào trong hoạt động này khớp với thông tin định danh bạn cung cấp",
                        HttpStatus.FORBIDDEN));
        CandidateRow candidate = new CandidateRow(
                row.rosterStudentId(), row.operationPlanId(), row.bookingId(),
                row.tourDate(), row.parentPhoneEncrypted(), row.parentPhoneMasked(), row.linkStatus());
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
        ParentTripLinkJdbcRepository.OperationPlanScopeRow row = parentTripLinkJdbcRepository
                .findOperationPlanScope(parent.profileId(), operationPlanId, parent.emailHash())
                .orElseThrow(() -> new AppException("PAR_TRIP_ACTIVITY_NOT_FOUND",
                        "No pending activity matches this parent email", HttpStatus.FORBIDDEN));
        return new OperationPlanScope(row.bookingId(), row.schoolId(), row.schoolName(), row.schoolAddress(), row.tourDate());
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
        ParentTripLinkJdbcRepository.ParentContextRow row = parentTripLinkJdbcRepository
                .findParentContextRow(accountId)
                .orElseThrow(() -> new AppException("PAR-014", "Parent profile not found for account", HttpStatus.FORBIDDEN));
        ParentContext parent = new ParentContext(
                accountId,
                row.profileId(),
                row.phoneNumber(),
                row.email(),
                studentIdentityService.emailLookupHash(row.email()));
        if (requireEmailHash && !StringUtils.hasText(parent.emailHash())) {
            throw new AppException("PAR-013", "Parent account email is required for trip linking", HttpStatus.FORBIDDEN);
        }
        return parent;
    }

    private Optional<UUID> findExistingLink(UUID parentProfileId, UUID operationPlanId, UUID rosterStudentId) {
        return parentTripLinkJdbcRepository.findExistingLink(parentProfileId, operationPlanId, rosterStudentId);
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
        if (!parentTripLinkJdbcRepository.activeLinkExists(parentProfileId, operationPlanId, rosterStudentId)) {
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
