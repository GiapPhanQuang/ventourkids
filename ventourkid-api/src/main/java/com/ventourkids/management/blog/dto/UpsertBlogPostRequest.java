package com.ventourkids.management.blog.dto;

import com.ventourkids.management.blog.entity.BlogPostCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;

public record UpsertBlogPostRequest(
        @NotBlank @Size(max = 200) String title,
        @NotBlank @Size(max = 500) String excerpt,
        @NotBlank @Size(max = 100_000) String content,
        @Size(max = 1000)
        @Pattern(
                regexp = "^$|https?://.+|/api/v1/public/blog-media/[0-9a-fA-F-]{36}$",
                message = "coverImageUrl must be an HTTP(S) URL or managed blog media URL")
        String coverImageUrl,
        @NotNull BlogPostCategory category,
        List<Map<String, Object>> media
) {
}
