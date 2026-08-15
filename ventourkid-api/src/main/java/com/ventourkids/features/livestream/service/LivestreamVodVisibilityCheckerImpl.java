package com.ventourkids.features.livestream.service;

import com.ventourkids.features.livestream.repository.LivestreamSessionRepository;
import com.ventourkids.features.media.service.LivestreamVodVisibilityChecker;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class LivestreamVodVisibilityCheckerImpl implements LivestreamVodVisibilityChecker {
    private final LivestreamSessionRepository sessionRepository;
    private final LivestreamAccessService accessService;

    public LivestreamVodVisibilityCheckerImpl(
            LivestreamSessionRepository sessionRepository,
            LivestreamAccessService accessService) {
        this.sessionRepository = sessionRepository;
        this.accessService = accessService;
    }

    @Override
    public boolean canViewLivestreamVod(UUID actorId, UUID livestreamSessionId) {
        if (actorId == null || livestreamSessionId == null) {
            return false;
        }
        return sessionRepository.findById(livestreamSessionId)
                .map(session -> accessService.canWatchReplay(actorId, session))
                .orElse(false);
    }
}
