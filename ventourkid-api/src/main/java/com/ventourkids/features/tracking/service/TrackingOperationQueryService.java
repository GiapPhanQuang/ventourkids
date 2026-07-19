package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.dto.TrackingOperationSummaryDto;
import com.ventourkids.features.tracking.repository.TrackingOperationAccessRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class TrackingOperationQueryService {
    private final TrackingOperationAccessRepository accessRepository;

    public TrackingOperationQueryService(TrackingOperationAccessRepository accessRepository) {
        this.accessRepository = accessRepository;
    }

    public Page<TrackingOperationSummaryDto> findAccessible(
            Authentication authentication,
            String keyword,
            Pageable pageable) {
        TrackingPrincipal principal = TrackingPrincipal.from(authentication)
                .orElseThrow(() -> new AppException(
                        TrackingErrorCodes.LOCATION_SCOPE_DENIED,
                        "Tracking scope denied",
                        HttpStatus.FORBIDDEN));
        return accessRepository.findAccessibleOperations(principal, keyword, pageable);
    }
}
