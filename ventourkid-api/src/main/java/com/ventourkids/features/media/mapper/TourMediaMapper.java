package com.ventourkids.features.media.mapper;

import com.ventourkids.features.media.dto.FaceMatchResponse;
import com.ventourkids.features.media.dto.MediaCommentResponse;
import com.ventourkids.features.media.dto.MediaInteractionResponse;
import com.ventourkids.features.media.dto.MediaItemResponse;
import com.ventourkids.features.media.dto.MediaUploadResponse;
import com.ventourkids.features.media.entity.FaceMatchStatus;
import com.ventourkids.features.media.entity.MediaFaceMatch;
import com.ventourkids.features.media.entity.TourMedia;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class TourMediaMapper {
    public MediaItemResponse toItemResponse(TourMedia media, String fileUrl, List<MediaFaceMatch> faceMatches) {
        return toItemResponse(media, fileUrl, faceMatches, null);
    }

    public MediaItemResponse toItemResponse(
            TourMedia media,
            String fileUrl,
            List<MediaFaceMatch> faceMatches,
            UUID viewerAccountId) {
        return toItemResponse(media, fileUrl, faceMatches, viewerAccountId, Map.of());
    }

    public MediaItemResponse toItemResponse(
            TourMedia media,
            String fileUrl,
            List<MediaFaceMatch> faceMatches,
            UUID viewerAccountId,
            Map<UUID, String> fullNamesByStudentId) {
        return toItemResponse(media, fileUrl, faceMatches, viewerAccountId, fullNamesByStudentId, false);
    }

    public MediaItemResponse toItemResponse(
            TourMedia media,
            String fileUrl,
            List<MediaFaceMatch> faceMatches,
            UUID viewerAccountId,
            Map<UUID, String> fullNamesByStudentId,
            boolean canDelete) {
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
                toFaceResponses(faceMatches, fullNamesByStudentId),
                toInteractionResponse(media.getInteractions(), viewerAccountId),
                thumbnailUrl(media.getInteractions()),
                canDelete);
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
        return toFaceResponses(faceMatches, java.util.Map.of());
    }

    /**
     * @param fullNamesByStudentId tên đầy đủ giải mã ở tầng đọc; ghi đè tên đã che lưu trong
     *                             media_face_matches. DB vẫn giữ bản che, chỉ response mới có
     *                             tên thật.
     */
    public List<FaceMatchResponse> toFaceResponses(
            List<MediaFaceMatch> faceMatches,
            java.util.Map<UUID, String> fullNamesByStudentId) {
        return safeFaceMatches(faceMatches).stream()
                .sorted(Comparator
                        .comparingInt((MediaFaceMatch match) -> faceMatchRank(match.getMatchStatus()))
                        .thenComparing(MediaFaceMatch::getConfidence, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(match -> toFaceResponse(match, fullNamesByStudentId))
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

    private FaceMatchResponse toFaceResponse(
            MediaFaceMatch match,
            java.util.Map<UUID, String> fullNamesByStudentId) {
        String fullName = match.getStudentId() == null
                ? null
                : fullNamesByStudentId.get(match.getStudentId());
        return new FaceMatchResponse(
                match.getId(),
                match.getStudentId(),
                StringUtils.hasText(fullName) ? fullName : match.getStudentDisplayName(),
                match.getConfidence(),
                match.getBoundingBox(),
                match.getProvider(),
                match.getMatchStatus());
    }

    public MediaInteractionResponse toInteractionResponse(Map<String, Object> interactions, UUID viewerAccountId) {
        Map<String, Object> safeInteractions = interactions == null ? Map.of() : interactions;
        List<Map<String, Object>> likes = objectList(safeInteractions.get("likes"));
        List<MediaCommentResponse> comments = objectList(safeInteractions.get("comments")).stream()
                .map(this::toCommentResponse)
                .filter(comment -> comment.id() != null && comment.accountId() != null)
                .sorted(Comparator.comparing(MediaCommentResponse::createdAt, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        boolean likedByCurrentUser = viewerAccountId != null && likes.stream()
                .map(like -> uuid(like.get("accountId")))
                .anyMatch(viewerAccountId::equals);
        return new MediaInteractionResponse(likes.size(), comments.size(), likedByCurrentUser, comments);
    }

    private MediaCommentResponse toCommentResponse(Map<String, Object> comment) {
        return new MediaCommentResponse(
                uuid(comment.get("id")),
                uuid(comment.get("accountId")),
                string(comment.get("authorName")),
                string(comment.get("content")),
                instant(comment.get("createdAt")));
    }

    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> objectList(Object value) {
        if (!(value instanceof List<?> rawList)) {
            return List.of();
        }
        List<Map<String, Object>> items = new ArrayList<>();
        for (Object rawItem : rawList) {
            if (rawItem instanceof Map<?, ?> rawMap) {
                Map<String, Object> item = new LinkedHashMap<>();
                rawMap.forEach((key, mapValue) -> {
                    if (key != null) {
                        item.put(key.toString(), mapValue);
                    }
                });
                items.add(item);
            }
        }
        return items;
    }

    private String string(Object value) {
        if (value == null) {
            return null;
        }
        String text = value.toString().trim();
        return text.isEmpty() ? null : text;
    }

    public String thumbnailUrl(Map<String, Object> interactions) {
        if (interactions == null) {
            return null;
        }
        return string(interactions.get("thumbnailUrl"));
    }

    private UUID uuid(Object value) {
        String text = string(value);
        if (text == null) {
            return null;
        }
        try {
            return UUID.fromString(text);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private Instant instant(Object value) {
        String text = string(value);
        if (text == null) {
            return null;
        }
        try {
            return Instant.parse(text);
        } catch (RuntimeException exception) {
            return null;
        }
    }
}
