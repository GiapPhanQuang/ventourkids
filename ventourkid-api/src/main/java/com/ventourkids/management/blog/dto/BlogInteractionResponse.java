package com.ventourkids.management.blog.dto;

import java.util.List;

public record BlogInteractionResponse(
        int likeCount,
        int commentCount,
        boolean likedByCurrentUser,
        List<BlogCommentResponse> comments
) {
}
