package com.ventourkids.features.identity.schoolregistration.service;

import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.RegistrationRequestStatus;
import com.ventourkids.features.identity.entity.School;
import com.ventourkids.features.identity.entity.SchoolRepresentativeProfile;
import com.ventourkids.features.identity.entity.SchoolRepresentativeRegistrationRequest;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.identity.repository.SchoolRepository;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import com.ventourkids.features.identity.repository.SchoolRepresentativeRegistrationRequestRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.stream.Collectors;

@Component
public class SchoolRepresentativeRegistrationRetentionJob {

    private static final Logger log = LoggerFactory.getLogger(SchoolRepresentativeRegistrationRetentionJob.class);

    private final SchoolRepresentativeRegistrationRequestRepository requestRepository;
    private final AccountRepository accountRepository;
    private final SchoolRepository schoolRepository;
    private final SchoolRepresentativeProfileRepository profileRepository;

    public SchoolRepresentativeRegistrationRetentionJob(
            SchoolRepresentativeRegistrationRequestRepository requestRepository,
            AccountRepository accountRepository,
            SchoolRepository schoolRepository,
            SchoolRepresentativeProfileRepository profileRepository) {
        this.requestRepository = requestRepository;
        this.accountRepository = accountRepository;
        this.schoolRepository = schoolRepository;
        this.profileRepository = profileRepository;
    }

    @Scheduled(cron = "0 0 2 * * ?") // Run at 2 AM every day
    @Transactional
    public void cleanupExpiredRequests() {
        log.info("Starting cleanup of expired school representative registration requests");
        
        Instant cutoffTime = Instant.now().minus(180, ChronoUnit.DAYS);

        // Fetch all requests that are still pending phone verification and older than 180 days
        List<SchoolRepresentativeRegistrationRequest> expiredRequests = requestRepository.findAll().stream()
                .filter(req -> req.getStatus() == RegistrationRequestStatus.PENDING_PHONE_VERIFICATION)
                .filter(req -> req.getCreatedAt().isBefore(cutoffTime))
                .collect(Collectors.toList());

        for (SchoolRepresentativeRegistrationRequest request : expiredRequests) {
            Account account = request.getAccount();
            School school = request.getSchool();
            SchoolRepresentativeProfile profile = request.getProfile();

            // Note: DocumentMetadata might need to be deleted from S3 as well, 
            // but usually S3 lifecycle rules handle that if tagged or based on prefix.
            // For now, we delete the relational data.
            requestRepository.delete(request);
            profileRepository.delete(profile);
            schoolRepository.delete(school);
            accountRepository.delete(account);
            
            log.debug("Deleted expired registration request: {}", request.getId());
        }
        
        log.info("Finished cleanup of expired requests. Total deleted: {}", expiredRequests.size());
    }
}
