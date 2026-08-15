package com.ventourkids.features.media.service;

import java.util.UUID;

/**
 * Optional hook so livestream audience rules can hide VOD posts from the media timeline.
 */
public interface LivestreamVodVisibilityChecker {
    boolean canViewLivestreamVod(UUID actorId, UUID livestreamSessionId);
}
