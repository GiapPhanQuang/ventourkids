package com.ventourkids.management.blog.controller;

import com.ventourkids.management.blog.dto.BlogInteractionResponse;
import com.ventourkids.management.blog.dto.BlogPostResponse;
import com.ventourkids.management.blog.entity.BlogPostCategory;
import com.ventourkids.management.blog.entity.BlogPostStatus;
import com.ventourkids.management.blog.service.BlogPostService;
import com.ventourkids.security.AccountStatusFilter;
import com.ventourkids.security.jwt.JwtAuthenticationFilter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = PublicBlogController.class,
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = {AccountStatusFilter.class, JwtAuthenticationFilter.class}))
@AutoConfigureMockMvc
class PublicBlogControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BlogPostService blogPostService;

    @Test
    void findPublishedReturnsDataForAuthenticatedRequest() throws Exception {
        BlogPostResponse response = new BlogPostResponse(
                UUID.randomUUID(),
                "lich-khoi-hanh",
                "Lịch khởi hành",
                "Thông tin lịch mới",
                "<p>Nội dung</p>",
                null,
                "VentourKids",
                BlogPostCategory.NEWS,
                BlogPostStatus.PUBLISHED,
                Instant.parse("2026-07-20T00:00:00Z"),
                Instant.parse("2026-07-20T00:00:00Z"),
                Instant.parse("2026-07-20T00:00:00Z"),
                NO_INTERACTIONS,
                List.of());
        // "guest" không phải UUID nên controller coi như khách chưa đăng nhập → viewer null.
        when(blogPostService.findPublished(BlogPostCategory.NEWS, "khoi hanh", null))
                .thenReturn(List.of(response));

        mockMvc.perform(get("/api/v1/public/blog-posts")
                        .with(user("guest"))
                        .param("category", "NEWS")
                        .param("keyword", "khoi hanh"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].slug").value("lich-khoi-hanh"));

        verify(blogPostService).findPublished(BlogPostCategory.NEWS, "khoi hanh", null);
    }

    @Test
    void findBySlugReturnsDataForAuthenticatedRequest() throws Exception {
        BlogPostResponse response = new BlogPostResponse(
                UUID.randomUUID(),
                "thong-bao",
                "Thông báo",
                "Tóm tắt",
                "<p>Nội dung</p>",
                null,
                "VentourKids",
                BlogPostCategory.ANNOUNCEMENT,
                BlogPostStatus.PUBLISHED,
                Instant.parse("2026-07-20T00:00:00Z"),
                Instant.parse("2026-07-20T00:00:00Z"),
                Instant.parse("2026-07-20T00:00:00Z"),
                NO_INTERACTIONS,
                List.of());
        when(blogPostService.findPublishedBySlug("thong-bao", null)).thenReturn(response);

        mockMvc.perform(get("/api/v1/public/blog-posts/{slug}", "thong-bao")
                        .with(user("guest")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.slug").value("thong-bao"));

        verify(blogPostService).findPublishedBySlug("thong-bao", null);
    }

    private static final BlogInteractionResponse NO_INTERACTIONS =
            new BlogInteractionResponse(0, 0, false, List.of());
}

