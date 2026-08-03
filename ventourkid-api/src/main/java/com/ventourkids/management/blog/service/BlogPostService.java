package com.ventourkids.management.blog.service;

import com.ventourkids.management.blog.dto.BlogPostResponse;
import com.ventourkids.management.blog.dto.UpsertBlogPostRequest;
import com.ventourkids.management.blog.entity.BlogPostCategory;
import com.ventourkids.management.blog.entity.BlogPostStatus;

import java.util.List;
import java.util.UUID;

public interface BlogPostService {
    BlogPostResponse create(UpsertBlogPostRequest request, UUID actorId);
    BlogPostResponse update(UUID id, UpsertBlogPostRequest request);
    BlogPostResponse publish(UUID id);
    BlogPostResponse archive(UUID id);
    BlogPostResponse findAdminById(UUID id);
    List<BlogPostResponse> findAdmin(BlogPostStatus status, String keyword);
    List<BlogPostResponse> findPublished(BlogPostCategory category, String keyword);
    BlogPostResponse findPublishedBySlug(String slug);

    /** viewerAccountId có thể null (khách chưa đăng nhập) — khi đó likedByCurrentUser luôn false. */
    List<BlogPostResponse> findPublished(BlogPostCategory category, String keyword, UUID viewerAccountId);
    BlogPostResponse findPublishedBySlug(String slug, UUID viewerAccountId);

    BlogPostResponse toggleLike(UUID postId, UUID actorId);
    BlogPostResponse addComment(UUID postId, UUID actorId, String content);
}
