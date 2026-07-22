package com.ventourkids.management.blog.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.management.blog.dto.UpsertBlogPostRequest;
import com.ventourkids.management.blog.entity.BlogPost;
import com.ventourkids.management.blog.entity.BlogPostCategory;
import com.ventourkids.management.blog.entity.BlogPostStatus;
import com.ventourkids.management.blog.repository.BlogPostRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BlogPostServiceImplTest {
    @Mock
    private BlogPostRepository repository;
    @Mock
    private AccountRepository accountRepository;
    @Mock
    private BlogHtmlSanitizer blogHtmlSanitizer;

    private BlogPostServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new BlogPostServiceImpl(repository, accountRepository, blogHtmlSanitizer);
    }

    @Test
    void createGeneratesStableVietnameseSlugAndDraftStatus() {
        UUID authorId = UUID.randomUUID();
        Account author = new Account();
        author.setFullName("Ban biên tập");
        when(accountRepository.findById(authorId)).thenReturn(Optional.of(author));
        when(blogHtmlSanitizer.sanitize(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
        when(repository.save(any(BlogPost.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.create(request("Hành trình Đà Lạt"), authorId);

        assertEquals("hanh-trinh-da-lat", response.slug());
        assertEquals(BlogPostStatus.DRAFT, response.status());
        assertEquals("Ban biên tập", response.authorName());
    }

    @Test
    void createThrowsWhenAuthorNotFound() {
        UUID authorId = UUID.randomUUID();
        when(accountRepository.findById(authorId)).thenReturn(Optional.empty());

        AppException error = assertThrows(AppException.class,
                () -> service.create(request("Tin mới"), authorId));

        assertEquals("BLOG_AUTHOR_NOT_FOUND", error.getCode());
    }

    @Test
    void createUsesDefaultAuthorNameWhenFullNameBlank() {
        UUID authorId = UUID.randomUUID();
        Account author = new Account();
        author.setFullName("   ");
        when(accountRepository.findById(authorId)).thenReturn(Optional.of(author));
        when(blogHtmlSanitizer.sanitize(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
        when(repository.save(any(BlogPost.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertEquals("VentourKids", service.create(request("Tin tức"), authorId).authorName());
    }

    @Test
    void createUsesFallbackSlugWhenTitleHasNoAlphanumericChars() {
        UUID authorId = UUID.randomUUID();
        Account author = new Account();
        author.setFullName("Ban biên tập");
        when(accountRepository.findById(authorId)).thenReturn(Optional.of(author));
        when(blogHtmlSanitizer.sanitize(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
        when(repository.save(any(BlogPost.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertEquals("bai-viet", service.create(request("###"), authorId).slug());
    }

    @Test
    void createPersistsCoverImageUrlWhenProvided() {
        UUID authorId = UUID.randomUUID();
        UUID mediaId = UUID.randomUUID();
        Account author = new Account();
        author.setFullName("Ban biên tập");
        when(accountRepository.findById(authorId)).thenReturn(Optional.of(author));
        when(blogHtmlSanitizer.sanitize(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
        when(repository.save(any(BlogPost.class))).thenAnswer(invocation -> invocation.getArgument(0));

        String coverUrl = "/api/v1/public/blog-media/" + mediaId;
        var response = service.create(
                new UpsertBlogPostRequest("Tin tức", "Tóm tắt", "<p>Nội dung</p>", coverUrl, BlogPostCategory.NEWS),
                authorId);

        assertEquals(coverUrl, response.coverImageUrl());
    }

    @Test
    void createSanitizesContentBeforeSave() {
        UUID authorId = UUID.randomUUID();
        Account author = new Account();
        author.setFullName("Ban biên tập");
        when(accountRepository.findById(authorId)).thenReturn(Optional.of(author));
        when(blogHtmlSanitizer.sanitize(anyString())).thenReturn("<p>An toàn</p>");
        when(repository.save(any(BlogPost.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.create(
                request("Tin tức"),
                authorId);

        assertEquals("<p>An toàn</p>", response.content());
    }

    @Test
    void createPersistsRequestFields() {
        UUID authorId = UUID.randomUUID();
        Account author = new Account();
        author.setFullName("Ban biên tập");
        when(accountRepository.findById(authorId)).thenReturn(Optional.of(author));
        when(blogHtmlSanitizer.sanitize(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
        when(repository.save(any(BlogPost.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var request = new UpsertBlogPostRequest(
                "Thông báo mới", "Mô tả ngắn", "<p>Chi tiết</p>", null, BlogPostCategory.TOUR_STORY);
        var response = service.create(request, authorId);

        assertEquals("Thông báo mới", response.title());
        assertEquals("Mô tả ngắn", response.excerpt());
        assertEquals(BlogPostCategory.TOUR_STORY, response.category());
    }

    @Test
    void duplicateSlugReceivesNumericSuffix() {
        UUID authorId = UUID.randomUUID();
        Account author = new Account();
        author.setFullName("VentourKids");
        when(accountRepository.findById(authorId)).thenReturn(Optional.of(author));
        when(blogHtmlSanitizer.sanitize(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
        when(repository.existsBySlug("tin-moi")).thenReturn(true);
        when(repository.save(any(BlogPost.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertEquals("tin-moi-2", service.create(request("Tin mới"), authorId).slug());
    }

    @Test
    void publicLookupNeverReturnsDraft() {
        when(repository.findBySlugAndStatus("ban-nhap", BlogPostStatus.PUBLISHED))
                .thenReturn(Optional.empty());

        assertThrows(AppException.class, () -> service.findPublishedBySlug("ban-nhap"));
    }

    @Test
    void publishSetsStatusAndTimestamp() {
        BlogPost post = post(BlogPostStatus.DRAFT);
        when(repository.findById(post.getId())).thenReturn(Optional.of(post));
        when(repository.save(any(BlogPost.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.publish(post.getId());

        assertEquals(BlogPostStatus.PUBLISHED, response.status());
        assertNotNull(response.publishedAt());
    }

    @Test
    void publishedListFiltersKeywordWithoutExposingOtherStatuses() {
        BlogPost matching = post(BlogPostStatus.PUBLISHED);
        matching.setTitle("Thông báo lịch khởi hành");
        matching.setExcerpt("Cập nhật cho nhà trường");
        matching.setPublishedAt(Instant.now());
        when(repository.findByStatusOrderByPublishedAtDesc(BlogPostStatus.PUBLISHED))
                .thenReturn(List.of(matching));

        assertEquals(1, service.findPublished(null, "khởi hành").size());
        assertEquals(1, service.findPublished(null, "khoi hanh").size());
        assertEquals(1, service.findPublished(null, "THONG BAO").size());
        assertEquals(0, service.findPublished(null, "không tồn tại").size());
    }

    private UpsertBlogPostRequest request(String title) {
        return new UpsertBlogPostRequest(title, "Tóm tắt bài viết", "<p>Nội dung bài viết an toàn.</p>",
                "/api/v1/public/blog-media/" + UUID.randomUUID(), BlogPostCategory.NEWS);
    }

    private BlogPost post(BlogPostStatus status) {
        BlogPost post = new BlogPost();
        post.setId(UUID.randomUUID());
        post.setSlug("bai-viet");
        post.setTitle("Bài viết");
        post.setExcerpt("Tóm tắt");
        post.setContent("Nội dung");
        post.setAuthorId(UUID.randomUUID());
        post.setAuthorName("VentourKids");
        post.setCategory(BlogPostCategory.NEWS);
        post.setStatus(status);
        return post;
    }
}
