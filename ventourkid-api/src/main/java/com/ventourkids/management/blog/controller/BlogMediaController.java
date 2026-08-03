package com.ventourkids.management.blog.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.management.blog.dto.BlogMediaUploadResponse;
import com.ventourkids.management.blog.entity.BlogMediaUsage;
import com.ventourkids.management.blog.service.BlogMediaService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
public class BlogMediaController {
    private final BlogMediaService blogMediaService;

    public BlogMediaController(BlogMediaService blogMediaService) {
        this.blogMediaService = blogMediaService;
    }

    @PostMapping(value = "/api/v1/blog-media", consumes = "multipart/form-data")
    @PreAuthorize("hasAuthority('BLOG_MANAGE')")
    public ResponseEntity<ApiResponse<BlogMediaUploadResponse>> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "CONTENT") BlogMediaUsage usage,
            Authentication authentication) {
        BlogMediaUploadResponse response = blogMediaService.upload(
                file, usage, UUID.fromString(authentication.getName()));
        return ResponseEntity.status(201)
                .body(ApiResponse.success("Blog media uploaded successfully", response));
    }

    @PostMapping(value = "/api/v1/blog-media/batch", consumes = "multipart/form-data")
    @PreAuthorize("hasAuthority('BLOG_MANAGE')")
    public ResponseEntity<ApiResponse<List<BlogMediaUploadResponse>>> uploadBatch(
            @RequestParam("files") List<MultipartFile> files,
            @RequestParam(defaultValue = "CONTENT") BlogMediaUsage usage,
            Authentication authentication) {
        List<BlogMediaUploadResponse> response = blogMediaService.uploadBatch(
                files, usage, UUID.fromString(authentication.getName()));
        return ResponseEntity.status(201)
                .body(ApiResponse.success("Blog media files uploaded successfully", response));
    }

    @GetMapping("/api/v1/public/blog-media/{id}")
    public ResponseEntity<Void> view(@PathVariable UUID id) {
        return ResponseEntity.status(302)
                .location(URI.create(blogMediaService.generatePublicUrl(id)))
                .build();
    }
}
