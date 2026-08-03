package com.ventourkids.management.blog.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.management.blog.dto.BlogPostResponse;
import com.ventourkids.management.blog.entity.BlogPostCategory;
import com.ventourkids.management.blog.service.BlogPostService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/public/blog-posts")
public class PublicBlogController {
    private final BlogPostService blogPostService;

    public PublicBlogController(BlogPostService blogPostService) {
        this.blogPostService = blogPostService;
    }

    @GetMapping
    public ApiResponse<List<BlogPostResponse>> findPublished(
            @RequestParam(required = false) BlogPostCategory category,
            @RequestParam(required = false) String keyword,
            Authentication authentication) {
        return ApiResponse.success("Published blog posts retrieved successfully",
                blogPostService.findPublished(category, keyword, viewerAccountId(authentication)));
    }

    @GetMapping("/{slug}")
    public ApiResponse<BlogPostResponse> findBySlug(
            @PathVariable String slug,
            Authentication authentication) {
        return ApiResponse.success("Published blog post retrieved successfully",
                blogPostService.findPublishedBySlug(slug, viewerAccountId(authentication)));
    }

    /** Endpoint công khai: khách chưa đăng nhập vẫn đọc được, chỉ là không có likedByCurrentUser. */
    private UUID viewerAccountId(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }
        try {
            return UUID.fromString(authentication.getName());
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}
