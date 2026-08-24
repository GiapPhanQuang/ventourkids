package com.ventourkids.management.blog.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.management.blog.dto.BlogPostResponse;
import com.ventourkids.management.blog.entity.BlogPostCategory;
import com.ventourkids.management.blog.service.BlogPostService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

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
            @RequestParam(required = false) String keyword) {
        return ApiResponse.success("Published blog posts retrieved successfully",
                blogPostService.findPublished(category, keyword));
    }

    @GetMapping("/{slug}")
    public ApiResponse<BlogPostResponse> findBySlug(@PathVariable String slug) {
        return ApiResponse.success("Published blog post retrieved successfully",
                blogPostService.findPublishedBySlug(slug));
    }
}
