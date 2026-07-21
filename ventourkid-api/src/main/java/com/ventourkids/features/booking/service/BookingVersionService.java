package com.ventourkids.features.booking.service;

import com.ventourkids.features.booking.dto.BookingVersionResponse;
import com.ventourkids.features.booking.dto.CreateProposalRequest;
import com.ventourkids.features.booking.dto.ProposalTemplateResponse;

import java.util.UUID;

public interface BookingVersionService {
    /** BR-08 (booking status gate), BR-09 (required fields), BR-10 (single active version). */
    BookingVersionResponse createProposal(UUID bookingId, CreateProposalRequest req, UUID salesProfileId, UUID actorAccountId);

    /** Loads the selected package's itinerary and base price for the assigned Sales Staff. */
    ProposalTemplateResponse getProposalTemplate(UUID bookingId, UUID salesProfileId);

    /** BR-112 — accepted version becomes immutable. */
    BookingVersionResponse accept(UUID versionId, UUID schoolRepProfileId, UUID actorAccountId);

    /** BR-110 — rejected version becomes VOID; booking returns to IN_CONSULTATION. */
    BookingVersionResponse reject(UUID versionId, String reason, UUID schoolRepProfileId, UUID actorAccountId);

    /** Returns the SENT (active) version if any, otherwise the most recent version by versionNo. */
    BookingVersionResponse findActiveOrLatest(UUID bookingId, UUID actorProfileId, java.util.Set<String> actorRoles);

    /** All versions of a booking (newest first) — sales reviews sent/superseded proposal versions. */
    java.util.List<BookingVersionResponse> findAllVersions(UUID bookingId, UUID actorProfileId,
            java.util.Set<String> actorRoles);
}
