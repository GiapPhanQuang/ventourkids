package com.ventourkids.features.livestream.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.livestream.dto.ParentActiveLivestreamResponse;
import com.ventourkids.features.livestream.service.LivestreamService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.List;
import java.util.UUID;

@Tag(name = "Parent Livestream", description = "API livestream dành cho phụ huynh")
@RestController
@RequestMapping("/api/v1/parent/livestreams")
public class ParentLivestreamController {

    private final LivestreamService livestreamService;

    public ParentLivestreamController(LivestreamService livestreamService) {
        this.livestreamService = livestreamService;
    }

    @Operation(summary = "Danh sách livestream đang phát mà phụ huynh được xem")
    @GetMapping("/active")
    public ApiResponse<List<ParentActiveLivestreamResponse>> listActiveForParent(Principal principal) {
        UUID accountId = UUID.fromString(principal.getName());
        List<ParentActiveLivestreamResponse> sessions = livestreamService.listActiveSessionsForParent(accountId);
        return ApiResponse.success("Active parent livestreams retrieved", sessions);
    }
}
