package com.ventourkids.management.blog.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.management.blog.dto.BlogPostResponse;
import com.ventourkids.management.blog.dto.UpsertBlogPostRequest;
import com.ventourkids.management.blog.entity.BlogPostStatus;
import com.ventourkids.management.blog.service.BlogPostService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/blog-posts")
@PreAuthorize("hasAuthority('BLOG_MANAGE')")
public class BlogPostController {
    private final BlogPostService blogPostService;

    public BlogPostController(BlogPostService blogPostService) {
        this.blogPostService = blogPostService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<BlogPostResponse>> create(
            @Valid @RequestBody UpsertBlogPostRequest request, Authentication authentication) {
        BlogPostResponse response = blogPostService.create(request, UUID.fromString(authentication.getName()));
        return ResponseEntity.status(201).body(ApiResponse.success("Blog post created successfully", response));
    }

    @GetMapping
    public ApiResponse<List<BlogPostResponse>> findAll(
            @RequestParam(required = false) BlogPostStatus status,
            @RequestParam(required = false) String keyword) {
        return ApiResponse.success("Blog posts retrieved successfully", blogPostService.findAdmin(status, keyword));
    }

    @GetMapping("/{id}")
    public ApiResponse<BlogPostResponse> findById(@PathVariable UUID id) {
        return ApiResponse.success("Blog post retrieved successfully", blogPostService.findAdminById(id));
    }

    @PutMapping("/{id}")
    public ApiResponse<BlogPostResponse> update(
            @PathVariable UUID id, @Valid @RequestBody UpsertBlogPostRequest request) {
        return ApiResponse.success("Blog post updated successfully", blogPostService.update(id, request));
    }

    @PatchMapping("/{id}/publish")
    public ApiResponse<BlogPostResponse> publish(@PathVariable UUID id) {
        return ApiResponse.success("Blog post published successfully", blogPostService.publish(id));
    }

    @PatchMapping("/{id}/archive")
    public ApiResponse<BlogPostResponse> archive(@PathVariable UUID id) {
        return ApiResponse.success("Blog post archived successfully", blogPostService.archive(id));
    }
}
