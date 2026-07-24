package com.ventourkids.features.media.mapper;

import com.ventourkids.features.media.dto.FaceMatchResponse;
import com.ventourkids.features.media.dto.MediaItemResponse;
import com.ventourkids.features.media.dto.MediaUploadResponse;
import com.ventourkids.features.media.entity.FaceMatchStatus;
import com.ventourkids.features.media.entity.MediaFaceMatch;
import com.ventourkids.features.media.entity.TourMedia;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;

@Component
public class TourMediaMapper {
    public MediaItemResponse toItemResponse(TourMedia media, String fileUrl, List<MediaFaceMatch> faceMatches) {
        return new MediaItemResponse(
                media.getId(),
                media.getTourId(),
                media.getActivityId(),
                media.getCheckpointId(),
                media.getGroupId(),
                media.getUploaderAccountId(),
                media.getUploaderRole(),
                media.getDocumentMetadataId(),
                fileUrl,
                media.getMediaType(),
                media.getStatus(),
                media.getCaption(),
                media.getRejectionReason(),
                media.getFaceProcessingStatus(),
                media.getFaceProcessingError(),
                media.getCapturedAt(),
                media.getCreatedAt(),
                toFaceResponses(faceMatches));
    }

    public MediaUploadResponse toUploadResponse(TourMedia media, List<MediaFaceMatch> faceMatches) {
        return new MediaUploadResponse(
                media.getId(),
                media.getDocumentMetadataId(),
                media.getMediaType(),
                media.getStatus(),
                media.getFaceProcessingStatus(),
                safeFaceMatches(faceMatches).size(),
                toFaceResponses(faceMatches));
    }

    public List<FaceMatchResponse> toFaceResponses(List<MediaFaceMatch> faceMatches) {
        return safeFaceMatches(faceMatches).stream()
                .sorted(Comparator
                        .comparingInt((MediaFaceMatch match) -> faceMatchRank(match.getMatchStatus()))
                        .thenComparing(MediaFaceMatch::getConfidence, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(this::toFaceResponse)
                .toList();
    }

    private List<MediaFaceMatch> safeFaceMatches(List<MediaFaceMatch> faceMatches) {
        return faceMatches == null ? Collections.emptyList() : faceMatches;
    }

    private int faceMatchRank(FaceMatchStatus status) {
        if (status == FaceMatchStatus.MATCHED) {
            return 0;
        }
        if (status == FaceMatchStatus.LOW_CONFIDENCE) {
            return 1;
        }
        if (status == FaceMatchStatus.UNKNOWN) {
            return 2;
        }
        return 9;
    }

    private FaceMatchResponse toFaceResponse(MediaFaceMatch match) {
        return new FaceMatchResponse(
                match.getId(),
                match.getStudentId(),
                match.getStudentDisplayName(),
                match.getConfidence(),
                match.getBoundingBox(),
                match.getProvider(),
                match.getMatchStatus());
    }
}
