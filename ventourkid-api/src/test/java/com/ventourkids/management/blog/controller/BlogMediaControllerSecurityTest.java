package com.ventourkids.management.blog.controller;

import com.ventourkids.management.blog.dto.BlogMediaUploadResponse;
import com.ventourkids.management.blog.entity.BlogMediaType;
import com.ventourkids.management.blog.entity.BlogMediaUsage;
import com.ventourkids.management.blog.service.BlogMediaService;
import com.ventourkids.security.AccountStatusFilter;
import com.ventourkids.security.jwt.JwtAuthenticationFilter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = BlogMediaController.class,
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = {AccountStatusFilter.class, JwtAuthenticationFilter.class}))
@AutoConfigureMockMvc
@Import(BlogMediaControllerSecurityTest.MethodSecurityTestConfig.class)
class BlogMediaControllerSecurityTest {

    private static final String ACTOR_ID = "00000000-0000-4000-8000-000000000001";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BlogMediaService blogMediaService;

    @Test
    void uploadDeniesUserWithoutBlogManagePermission() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "cover.png",
                "image/png",
                new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47});

        mockMvc.perform(multipart("/api/v1/blog-media")
                        .file(file)
                        .param("usage", "COVER")
                        .with(csrf())
                        .with(user(ACTOR_ID).authorities(new SimpleGrantedAuthority("DESTINATION_VIEW"))))
                .andExpect(status().isForbidden());

        verify(blogMediaService, never()).upload(any(), any(), any());
    }

    @Test
    void uploadAllowsUserWithBlogManagePermission() throws Exception {
        UUID mediaId = UUID.fromString("00000000-0000-4000-8000-0000000000B1");
        when(blogMediaService.upload(any(), eq(BlogMediaUsage.COVER), any(UUID.class)))
                .thenReturn(new BlogMediaUploadResponse(
                        mediaId,
                        "/api/v1/public/blog-media/" + mediaId,
                        "cover.png",
                        "image/png",
                        1024L,
                        BlogMediaType.IMAGE,
                        BlogMediaUsage.COVER));

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "cover.png",
                "image/png",
                new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47});

        mockMvc.perform(multipart("/api/v1/blog-media")
                        .file(file)
                        .param("usage", "COVER")
                        .with(csrf())
                        .with(user(ACTOR_ID).authorities(new SimpleGrantedAuthority("BLOG_MANAGE"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(mediaId.toString()));
    }

    @Test
    void viewRedirectsToGeneratedPublicUrl() throws Exception {
        UUID mediaId = UUID.randomUUID();
        when(blogMediaService.generatePublicUrl(mediaId)).thenReturn("https://cdn.example.com/blog-media/test.png");

        mockMvc.perform(get("/api/v1/public/blog-media/{id}", mediaId)
                        .with(user("guest").authorities(new SimpleGrantedAuthority("BLOG_PUBLIC_VIEW"))))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "https://cdn.example.com/blog-media/test.png"));
    }

    @TestConfiguration
    @EnableMethodSecurity
    static class MethodSecurityTestConfig {
    }
}

