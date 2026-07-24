package com.ventourkids.management.blog.repository;

import com.ventourkids.management.blog.entity.BlogPost;
import com.ventourkids.management.blog.entity.BlogPostCategory;
import com.ventourkids.management.blog.entity.BlogPostStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BlogPostRepository extends JpaRepository<BlogPost, UUID> {
    boolean existsBySlug(String slug);

    Optional<BlogPost> findBySlugAndStatus(String slug, BlogPostStatus status);

    List<BlogPost> findAllByOrderByUpdatedAtDesc();

    List<BlogPost> findByStatusOrderByPublishedAtDesc(BlogPostStatus status);

    List<BlogPost> findByStatusAndCategoryOrderByPublishedAtDesc(
            BlogPostStatus status, BlogPostCategory category);
}
