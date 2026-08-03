package com.ventourkids.features.media.dto;

import java.util.List;

public record MediaInteractionResponse(
        int likeCount,
        int commentCount,
        boolean likedByCurrentUser,
        List<MediaCommentResponse> comments
) {
}
