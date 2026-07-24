package com.ventourkids.management.blog.service;

import com.ventourkids.common.exception.AppException;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlogHtmlSanitizerTest {
    private final BlogHtmlSanitizer sanitizer = new BlogHtmlSanitizer();

    @Test
    void stripsScriptTagsAndKeepsSafeMarkup() {
        String mediaUrl = "/api/v1/public/blog-media/" + UUID.randomUUID();
        String clean = sanitizer.sanitize(
                "<p>Xin chào</p><script>alert(1)</script><img src=\"" + mediaUrl
                        + "\" alt=\"cover\" title=\"Ảnh đại diện\" />");

        assertTrue(clean.contains("Xin chào"));
        assertTrue(clean.contains(mediaUrl));
        assertTrue(clean.contains("title=\"Ảnh đại diện\""));
        assertFalse(clean.toLowerCase().contains("script"));
    }

    @Test
    void removesExternalImageSources() {
        String clean = sanitizer.sanitize("<p>Text</p><img src=\"https://evil.example/x.jpg\" alt=\"x\" />");

        assertTrue(clean.contains("<p>Text</p>"));
        assertFalse(clean.contains("evil.example"));
    }

    @Test
    void rejectsEmptyContent() {
        assertThrows(AppException.class, () -> sanitizer.sanitize("<p>   </p>"));
    }

    @Test
    void rejectsBlankStringContent() {
        AppException error = assertThrows(AppException.class, () -> sanitizer.sanitize("   "));

        assertEquals("BLOG_CONTENT_REQUIRED", error.getCode());
    }

    @Test
    void keepsManagedMediaWhenHtmlHasOnlyImage() {
        String mediaUrl = "/api/v1/public/blog-media/" + UUID.randomUUID();
        String clean = sanitizer.sanitize("<img src=\"" + mediaUrl + "\" alt=\"cover\" />");

        assertTrue(clean.contains(mediaUrl));
    }

    @Test
    void removesExternalVideoSources() {
        String clean = sanitizer.sanitize(
                "<video src=\"https://evil.example/clip.mp4\" controls></video><p>An toàn</p>");

        assertTrue(clean.contains("An toàn"));
        assertFalse(clean.contains("evil.example"));
    }
}
