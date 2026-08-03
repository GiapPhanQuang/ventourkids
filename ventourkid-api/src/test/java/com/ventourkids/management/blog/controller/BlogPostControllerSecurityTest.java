package com.ventourkids.management.blog.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.management.blog.dto.BlogInteractionResponse;
import com.ventourkids.management.blog.dto.BlogPostResponse;
import com.ventourkids.management.blog.dto.UpsertBlogPostRequest;
import com.ventourkids.management.blog.entity.BlogPostCategory;
import com.ventourkids.management.blog.entity.BlogPostStatus;
import com.ventourkids.management.blog.service.BlogPostService;
import com.ventourkids.security.AccountStatusFilter;
import com.ventourkids.security.jwt.JwtAuthenticationFilter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = BlogPostController.class,
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = {AccountStatusFilter.class, JwtAuthenticationFilter.class}))
@AutoConfigureMockMvc
@Import(BlogPostControllerSecurityTest.MethodSecurityTestConfig.class)
class BlogPostControllerSecurityTest {

    private static final String ACTOR_ID = "00000000-0000-4000-8000-000000000001";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private BlogPostService blogPostService;

    @Test
    void createDeniesUserWithoutBlogManagePermission() throws Exception {
        mockMvc.perform(post("/api/v1/blog-posts")
                        .with(csrf())
                        .with(user(ACTOR_ID).authorities(new SimpleGrantedAuthority("DESTINATION_VIEW")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRequest())))
                .andExpect(status().isForbidden());

        verify(blogPostService, never()).create(any(), any());
    }

    @Test
    void createAllowsUserWithBlogManagePermission() throws Exception {
        UUID id = UUID.fromString("00000000-0000-4000-8000-000000000099");
        when(blogPostService.create(any(UpsertBlogPostRequest.class), any(UUID.class)))
                .thenReturn(new BlogPostResponse(
                        id,
                        "tin-moi",
                        "Tin mới",
                        "Tóm tắt",
                        "<p>Nội dung</p>",
                        null,
                        "VentourKids",
                        BlogPostCategory.NEWS,
                        BlogPostStatus.DRAFT,
                        null,
                        Instant.parse("2026-07-20T00:00:00Z"),
                        Instant.parse("2026-07-20T00:00:00Z"),
                        new BlogInteractionResponse(0, 0, false, List.of()),
                        List.of()));

        mockMvc.perform(post("/api/v1/blog-posts")
                        .with(csrf())
                        .with(user(ACTOR_ID).authorities(new SimpleGrantedAuthority("BLOG_MANAGE")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRequest())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(id.toString()))
                .andExpect(jsonPath("$.data.slug").value("tin-moi"));
    }

    @Test
    void createRejectsInvalidPayload() throws Exception {
        UpsertBlogPostRequest invalid = new UpsertBlogPostRequest(
                " ",
                "Tóm tắt",
                "<p>Nội dung</p>",
                null,
                BlogPostCategory.NEWS,
                List.of());

        mockMvc.perform(post("/api/v1/blog-posts")
                        .with(csrf())
                        .with(user(ACTOR_ID).authorities(new SimpleGrantedAuthority("BLOG_MANAGE")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest());

        verify(blogPostService, never()).create(any(), any());
    }

    private UpsertBlogPostRequest validRequest() {
        return new UpsertBlogPostRequest(
                "Tin mới",
                "Tóm tắt",
                "<p>Nội dung</p>",
                "/api/v1/public/blog-media/" + UUID.randomUUID(),
                BlogPostCategory.NEWS,
                List.of());
    }

    @TestConfiguration
    @EnableMethodSecurity
    static class MethodSecurityTestConfig {
    }
}

