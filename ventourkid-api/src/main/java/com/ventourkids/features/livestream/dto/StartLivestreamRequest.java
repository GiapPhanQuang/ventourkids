package com.ventourkids.features.livestream.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * Request body cho API khởi tạo livestream ({@code POST /api/v1/livestreams/start}).
 *
 * <p>Tour Guide gửi request này để tạo phòng LiveKit và nhận lại Access Token
 * với quyền publish media.</p>
 *
 * @param tourId UUID của tour mà Guide muốn phát sóng.
 */
public record StartLivestreamRequest(
        @NotNull(message = "tourId is required")
        UUID tourId
) {}
