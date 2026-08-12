package com.ventourkids.management.blog.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.management.blog.dto.BlogCommentRequest;
import com.ventourkids.management.blog.dto.BlogPostResponse;
import com.ventourkids.management.blog.service.BlogPostService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Thích và bình luận bài blog. Tách khỏi PublicBlogController vì đọc bài là công khai
 * còn tương tác thì bắt buộc có tài khoản — lượt thích được tính theo account.
 */
@Tag(name = "Blog interactions", description = "Per-account likes and comments on published blog posts")
@RestController
@RequestMapping("/api/v1/blog-posts")
public class BlogInteractionController {
    private final BlogPostService blogPostService;

    public BlogInteractionController(BlogPostService blogPostService) {
        this.blogPostService = blogPostService;
    }

    @Operation(summary = "Toggle current account like on a published blog post")
    @PostMapping("/{postId}/like")
    public ApiResponse<BlogPostResponse> toggleLike(
            @PathVariable UUID postId,
            Authentication authentication) {
        return ApiResponse.success("Blog post like updated",
                blogPostService.toggleLike(postId, actorId(authentication)));
    }

    @Operation(summary = "Add a comment to a published blog post")
    @PostMapping("/{postId}/comments")
    public ApiResponse<BlogPostResponse> addComment(
            @PathVariable UUID postId,
            @Valid @RequestBody BlogCommentRequest request,
            Authentication authentication) {
        return ApiResponse.success("Blog post comment saved",
                blogPostService.addComment(postId, actorId(authentication), request.content()));
    }

    private UUID actorId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
