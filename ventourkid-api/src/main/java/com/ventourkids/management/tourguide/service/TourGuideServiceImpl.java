package com.ventourkids.management.tourguide.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.TourGuideProfile;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.identity.repository.AccountRoleAssignmentRepository;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.management.tourguide.dto.RegisterTourGuideRequest;
import com.ventourkids.management.tourguide.dto.TourGuideResponse;
import com.ventourkids.management.tourguide.dto.UnregisteredAccountResponse;
import com.ventourkids.management.tourguide.dto.UpdateTourGuideRequest;
import com.ventourkids.management.tourguide.entity.TourGuideStatus;
import com.ventourkids.management.tourguide.event.TourGuideEvents;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class TourGuideServiceImpl implements TourGuideService {

    private static final String ROLE_TOUR_GUIDE = "TOUR_GUIDE";

    private final TourGuideProfileRepository tourGuideProfileRepository;
    private final AccountRepository accountRepository;
    private final AccountRoleAssignmentRepository accountRoleAssignmentRepository;
    private final ApplicationEventPublisher eventPublisher;

    public TourGuideServiceImpl(TourGuideProfileRepository tourGuideProfileRepository,
            AccountRepository accountRepository,
            AccountRoleAssignmentRepository accountRoleAssignmentRepository,
            ApplicationEventPublisher eventPublisher) {
        this.tourGuideProfileRepository = tourGuideProfileRepository;
        this.accountRepository = accountRepository;
        this.accountRoleAssignmentRepository = accountRoleAssignmentRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public TourGuideResponse register(RegisterTourGuideRequest req, UUID actorAccountId) {
        Account account = accountRepository.findById(req.getAccountId())
                .orElseThrow(() -> new AppException("TGD_ACCOUNT_NOT_FOUND",
                        "Account not found", HttpStatus.NOT_FOUND));
        if (!accountRoleAssignmentRepository.existsByAccount_IdAndRole_Code(account.getId(), ROLE_TOUR_GUIDE)) {
            throw new AppException("TGD_ACCOUNT_NOT_TOUR_GUIDE",
                    "Account does not have the TOUR_GUIDE role", HttpStatus.UNPROCESSABLE_ENTITY);
        }
        tourGuideProfileRepository.findByAccount_Id(account.getId()).ifPresent(p -> {
            throw new AppException("TGD_PROFILE_ALREADY_EXISTS",
                    "Tour guide profile already exists for this account", HttpStatus.CONFLICT);
        });

        TourGuideProfile profile = new TourGuideProfile();
        profile.setAccount(account);
        profile.setGuideCode(String.format("TG-%04d", tourGuideProfileRepository.nextGuideCodeSeq()));
        profile.setLicenseUrl(StringUtils.hasText(req.getLicenseUrl()) ? req.getLicenseUrl().trim() : null);
        profile.setStatus(TourGuideStatus.ACTIVE);
        TourGuideProfile saved = tourGuideProfileRepository.save(profile);

        eventPublisher.publishEvent(new TourGuideEvents.Registered(
                saved.getId(), account.getId(), saved.getGuideCode(), actorAccountId, Instant.now()));
        return toResponse(saved);
    }

    @Override
    @Transactional
    public TourGuideResponse update(UUID id, UpdateTourGuideRequest req, UUID actorAccountId) {
        TourGuideProfile profile = getOrThrow(id);
        profile.setLicenseUrl(StringUtils.hasText(req.getLicenseUrl()) ? req.getLicenseUrl().trim() : null);
        return toResponse(tourGuideProfileRepository.save(profile));
    }

    @Override
    @Transactional(readOnly = true)
    public TourGuideResponse findById(UUID id) {
        return toResponse(getOrThrow(id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<TourGuideResponse> findAll(TourGuideStatus statusFilter, String keyword) {
        // Pattern "%...%" viết thường đã dựng sẵn ở Java — xem TourGuideProfileRepository.search.
        String kw = StringUtils.hasText(keyword) ? "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%" : null;
        return tourGuideProfileRepository.search(statusFilter, kw).stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<UnregisteredAccountResponse> findUnregisteredAccounts() {
        return tourGuideProfileRepository.findUnregisteredTourGuideAccounts().stream()
                .map(a -> new UnregisteredAccountResponse(a.getId(), a.getFullName(), a.getEmail(), a.getPhoneNumber()))
                .toList();
    }

    @Override
    @Transactional
    public TourGuideResponse activate(UUID id, UUID actorAccountId) {
        return changeStatus(id, TourGuideStatus.ACTIVE, actorAccountId, "TGD_ALREADY_ACTIVE",
                "Tour guide is already active");
    }

    @Override
    @Transactional
    public TourGuideResponse deactivate(UUID id, UUID actorAccountId) {
        return changeStatus(id, TourGuideStatus.INACTIVE, actorAccountId, "TGD_ALREADY_INACTIVE",
                "Tour guide is already inactive");
    }

    private TourGuideResponse changeStatus(UUID id, TourGuideStatus target, UUID actorAccountId,
            String redundantCode, String redundantMsg) {
        TourGuideProfile profile = getOrThrow(id);
        if (profile.getStatus() == target) {
            throw new AppException(redundantCode, redundantMsg, HttpStatus.CONFLICT);
        }
        String from = profile.getStatus().name();
        profile.setStatus(target);
        TourGuideProfile saved = tourGuideProfileRepository.save(profile);
        eventPublisher.publishEvent(new TourGuideEvents.StatusChanged(
                saved.getId(), from, target.name(), actorAccountId, Instant.now()));
        return toResponse(saved);
    }

    private TourGuideProfile getOrThrow(UUID id) {
        return tourGuideProfileRepository.findById(id)
                .orElseThrow(() -> new AppException("TGD_GUIDE_NOT_FOUND",
                        "Tour guide not found", HttpStatus.NOT_FOUND));
    }

    private TourGuideResponse toResponse(TourGuideProfile p) {
        Account a = p.getAccount();
        return new TourGuideResponse(
                p.getId(), p.getGuideCode(), p.getStatus(), p.getLicenseUrl(),
                a.getId(), a.getFullName(), a.getEmail(), a.getPhoneNumber(),
                p.getCreatedAt(), p.getUpdatedAt());
    }
}
