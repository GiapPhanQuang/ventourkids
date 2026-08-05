package com.ventourkids.management.blog.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "blog_posts")
public class BlogPost {
    @Id
    private UUID id;

    @Column(nullable = false, unique = true, length = 180)
    private String slug;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, length = 500)
    private String excerpt;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "title_i18n", columnDefinition = "jsonb")
    private Map<String, String> titleI18n = new HashMap<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "excerpt_i18n", columnDefinition = "jsonb")
    private Map<String, String> excerptI18n = new HashMap<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "content_i18n", columnDefinition = "jsonb")
    private Map<String, String> contentI18n = new HashMap<>();

    @Column(name = "cover_image_url", length = 1000)
    private String coverImageUrl;

    @Column(name = "author_id", nullable = false)
    private UUID authorId;

    @Column(name = "author_name", nullable = false, length = 120)
    private String authorName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private BlogPostCategory category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BlogPostStatus status = BlogPostStatus.DRAFT;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        if (id == null) {
            id = UUID.randomUUID();
        }
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getSlug() { return slug; }
    public void setSlug(String slug) { this.slug = slug; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getExcerpt() { return excerpt; }
    public void setExcerpt(String excerpt) { this.excerpt = excerpt; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public String getCoverImageUrl() { return coverImageUrl; }
    public void setCoverImageUrl(String coverImageUrl) { this.coverImageUrl = coverImageUrl; }
    public UUID getAuthorId() { return authorId; }
    public void setAuthorId(UUID authorId) { this.authorId = authorId; }
    public String getAuthorName() { return authorName; }
    public void setAuthorName(String authorName) { this.authorName = authorName; }
    public BlogPostCategory getCategory() { return category; }
    public void setCategory(BlogPostCategory category) { this.category = category; }
    public BlogPostStatus getStatus() { return status; }
    public void setStatus(BlogPostStatus status) { this.status = status; }
    public Instant getPublishedAt() { return publishedAt; }
    public void setPublishedAt(Instant publishedAt) { this.publishedAt = publishedAt; }
    public Map<String, String> getTitleI18n() { return titleI18n != null ? titleI18n : new HashMap<>(); }
    public void setTitleI18n(Map<String, String> titleI18n) { this.titleI18n = titleI18n != null ? titleI18n : new HashMap<>(); }
    public Map<String, String> getExcerptI18n() { return excerptI18n != null ? excerptI18n : new HashMap<>(); }
    public void setExcerptI18n(Map<String, String> excerptI18n) { this.excerptI18n = excerptI18n != null ? excerptI18n : new HashMap<>(); }
    public Map<String, String> getContentI18n() { return contentI18n != null ? contentI18n : new HashMap<>(); }
    public void setContentI18n(Map<String, String> contentI18n) { this.contentI18n = contentI18n != null ? contentI18n : new HashMap<>(); }

    public String getLocalizedTitle(String languageCode) {
        if (languageCode != null && titleI18n != null && titleI18n.containsKey(languageCode.toLowerCase())) {
            String val = titleI18n.get(languageCode.toLowerCase());
            if (val != null && !val.isBlank()) return val;
        }
        return titleI18n != null ? titleI18n.getOrDefault("vi", title) : title;
    }

    public String getLocalizedExcerpt(String languageCode) {
        if (languageCode != null && excerptI18n != null && excerptI18n.containsKey(languageCode.toLowerCase())) {
            String val = excerptI18n.get(languageCode.toLowerCase());
            if (val != null) return val;
        }
        return excerptI18n != null ? excerptI18n.getOrDefault("vi", excerpt) : excerpt;
    }

    public String getLocalizedContent(String languageCode) {
        if (languageCode != null && contentI18n != null && contentI18n.containsKey(languageCode.toLowerCase())) {
            String val = contentI18n.get(languageCode.toLowerCase());
            if (val != null) return val;
        }
        return contentI18n != null ? contentI18n.getOrDefault("vi", content) : content;
    }

    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "media", nullable = false, columnDefinition = "jsonb")
    private List<Map<String, Object>> media = new ArrayList<>();

    public List<Map<String, Object>> getMedia() { return media; }
    public void setMedia(List<Map<String, Object>> media) {
        this.media = media != null ? media : new ArrayList<>();
    }

    /**
     * Cùng cấu trúc với tour_media.interactions: {"likes": [{accountId, likedAt}],
     * "comments": [{id, accountId, content, createdAt}]}. Lượt thích tính theo account,
     * không phải cờ bật/tắt trên bài viết.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "interactions", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> interactions = new LinkedHashMap<>();

    public Map<String, Object> getInteractions() { return interactions; }
    public void setInteractions(Map<String, Object> interactions) {
        this.interactions = interactions == null ? new LinkedHashMap<>() : interactions;
    }
}
