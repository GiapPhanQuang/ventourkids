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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BlogPostServiceImplTest {
    @Mock
    private BlogPostRepository repository;
    @Mock
    private AccountRepository accountRepository;
    @Mock
    private BlogHtmlSanitizer blogHtmlSanitizer;
    @Mock
    private com.ventourkids.common.identity.AccountDisplayNameResolver accountDisplayNameResolver;

    private BlogPostServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new BlogPostServiceImpl(
                repository, accountRepository, blogHtmlSanitizer, accountDisplayNameResolver);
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
    void likeCountsEachAccountSeparatelyAndTogglesOnlyItsOwnLike() {
        UUID postId = UUID.randomUUID();
        UUID firstAccount = UUID.randomUUID();
        UUID secondAccount = UUID.randomUUID();
        BlogPost post = publishedPost(postId);
        when(repository.findById(postId)).thenReturn(Optional.of(post));
        when(repository.save(any(BlogPost.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var afterFirst = service.toggleLike(postId, firstAccount);
        assertEquals(1, afterFirst.interactions().likeCount());
        assertTrue(afterFirst.interactions().likedByCurrentUser());

        var afterSecond = service.toggleLike(postId, secondAccount);
        assertEquals(2, afterSecond.interactions().likeCount());
        assertTrue(afterSecond.interactions().likedByCurrentUser());

        // Account thứ nhất bỏ thích: chỉ lượt của chính nó biến mất.
        var afterUnlike = service.toggleLike(postId, firstAccount);
        assertEquals(1, afterUnlike.interactions().likeCount());
        assertFalse(afterUnlike.interactions().likedByCurrentUser());

        // Người xem là account thứ hai vẫn thấy mình đang thích.
        assertTrue(service.findPublishedBySlug(post.getSlug(), secondAccount)
                .interactions().likedByCurrentUser());
    }

    @Test
    void addCommentStoresAuthorAndKeepsPreviousComments() {
        UUID postId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        BlogPost post = publishedPost(postId);
        when(repository.findById(postId)).thenReturn(Optional.of(post));
        when(repository.save(any(BlogPost.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(accountDisplayNameResolver.resolve(accountId)).thenReturn("Phụ huynh An");

        service.addComment(postId, accountId, "Ảnh đẹp quá");
        var response = service.addComment(postId, accountId, "Cảm ơn cô giáo");

        assertEquals(2, response.interactions().commentCount());
        assertEquals("Phụ huynh An", response.interactions().comments().get(0).authorName());
        assertEquals("Ảnh đẹp quá", response.interactions().comments().get(0).content());
    }

    @Test
    void addCommentRejectsBlankContent() {
        UUID postId = UUID.randomUUID();
        BlogPost post = publishedPost(postId);
        when(repository.findById(postId)).thenReturn(Optional.of(post));

        AppException error = assertThrows(AppException.class,
                () -> service.addComment(postId, UUID.randomUUID(), "   "));

        assertEquals("BLOG_COMMENT_EMPTY", error.getCode());
    }

    @Test
    void interactionsRejectedOnUnpublishedPost() {
        UUID postId = UUID.randomUUID();
        BlogPost post = publishedPost(postId);
        post.setStatus(BlogPostStatus.DRAFT);
        when(repository.findById(postId)).thenReturn(Optional.of(post));

        AppException error = assertThrows(AppException.class,
                () -> service.toggleLike(postId, UUID.randomUUID()));

        assertEquals("BLOG_POST_NOT_PUBLISHED", error.getCode());
    }

    private BlogPost publishedPost(UUID postId) {
        BlogPost post = new BlogPost();
        post.setId(postId);
        post.setSlug("bai-viet-mau");
        post.setTitle("Bài viết mẫu");
        post.setExcerpt("Tóm tắt");
        post.setContent("<p>Nội dung</p>");
        post.setAuthorId(UUID.randomUUID());
        post.setAuthorName("Ban biên tập");
        post.setCategory(BlogPostCategory.NEWS);
        post.setStatus(BlogPostStatus.PUBLISHED);
        lenient().when(repository.findBySlugAndStatus(post.getSlug(), BlogPostStatus.PUBLISHED))
                .thenReturn(Optional.of(post));
        return post;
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
                new UpsertBlogPostRequest("Tin tức", "Tóm tắt", "<p>Nội dung</p>", coverUrl, BlogPostCategory.NEWS, List.of()),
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
                "Thông báo mới", "Mô tả ngắn", "<p>Chi tiết</p>", null, BlogPostCategory.TOUR_STORY, List.of());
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

        assertThrows(AppException.class, () -> service.findPublishedBySlug("ban-nhap", null));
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
    void publishRejectsAlreadyPublishedPost() {
        BlogPost post = post(BlogPostStatus.PUBLISHED);
        when(repository.findById(post.getId())).thenReturn(Optional.of(post));

        AppException error = assertThrows(AppException.class, () -> service.publish(post.getId()));

        assertEquals("BLOG_ALREADY_PUBLISHED", error.getCode());
    }

    @Test
    void archiveChangesStatusToArchived() {
        BlogPost post = post(BlogPostStatus.PUBLISHED);
        when(repository.findById(post.getId())).thenReturn(Optional.of(post));
        when(repository.save(any(BlogPost.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.archive(post.getId());

        assertEquals(BlogPostStatus.ARCHIVED, response.status());
    }

    @Test
    void archiveRejectsAlreadyArchivedPost() {
        BlogPost post = post(BlogPostStatus.ARCHIVED);
        when(repository.findById(post.getId())).thenReturn(Optional.of(post));

        AppException error = assertThrows(AppException.class, () -> service.archive(post.getId()));

        assertEquals("BLOG_ALREADY_ARCHIVED", error.getCode());
    }

    @Test
    void updateRejectsArchivedPost() {
        BlogPost post = post(BlogPostStatus.ARCHIVED);
        when(repository.findById(post.getId())).thenReturn(Optional.of(post));

        AppException error = assertThrows(AppException.class, () -> service.update(post.getId(), request("Mới")));

        assertEquals("BLOG_ARCHIVED_READ_ONLY", error.getCode());
    }

    @Test
    void updateAppliesTrimAndNullifiesBlankCoverImage() {
        BlogPost post = post(BlogPostStatus.DRAFT);
        when(repository.findById(post.getId())).thenReturn(Optional.of(post));
        when(blogHtmlSanitizer.sanitize(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
        when(repository.save(any(BlogPost.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.update(post.getId(), new UpsertBlogPostRequest(
                "  Tiêu đề mới  ",
                "  Tóm tắt mới  ",
                "<p>Nội dung mới</p>",
                "   ",
                BlogPostCategory.ANNOUNCEMENT,
                List.of()));

        assertEquals("Tiêu đề mới", response.title());
        assertEquals("Tóm tắt mới", response.excerpt());
        assertEquals(BlogPostCategory.ANNOUNCEMENT, response.category());
        assertNull(response.coverImageUrl());
    }

    @Test
    void findPublishedBySlugReturnsPublishedPost() {
        BlogPost post = post(BlogPostStatus.PUBLISHED);
        post.setSlug("tin-moi");
        when(repository.findBySlugAndStatus("tin-moi", BlogPostStatus.PUBLISHED)).thenReturn(Optional.of(post));

        var response = service.findPublishedBySlug("tin-moi", null);

        assertEquals("tin-moi", response.slug());
        assertEquals(BlogPostStatus.PUBLISHED, response.status());
    }

    @Test
    void findAdminByIdThrowsWhenPostMissing() {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.empty());

        AppException error = assertThrows(AppException.class, () -> service.findAdminById(id));

        assertEquals("BLOG_POST_NOT_FOUND", error.getCode());
    }

    @Test
    void findAdminFiltersByStatusAndKeywordAccentInsensitive() {
        BlogPost draft = post(BlogPostStatus.DRAFT);
        draft.setTitle("Thông báo nội bộ");
        draft.setExcerpt("Dùng cho quản trị");

        BlogPost published = post(BlogPostStatus.PUBLISHED);
        published.setTitle("Lịch khởi hành");
        published.setExcerpt("Thông báo phụ huynh");

        when(repository.findAllByOrderByUpdatedAtDesc()).thenReturn(List.of(draft, published));

        var filtered = service.findAdmin(BlogPostStatus.DRAFT, "thong bao");

        assertEquals(1, filtered.size());
        assertEquals(BlogPostStatus.DRAFT, filtered.get(0).status());
    }

    @Test
    void findPublishedByCategoryUsesCategoryQuery() {
        BlogPost post = post(BlogPostStatus.PUBLISHED);
        post.setCategory(BlogPostCategory.NEWS);
        post.setTitle("Tin khởi hành");
        post.setExcerpt("Thông tin mới");
        when(repository.findByStatusAndCategoryOrderByPublishedAtDesc(BlogPostStatus.PUBLISHED, BlogPostCategory.NEWS))
                .thenReturn(List.of(post));

        var result = service.findPublished(BlogPostCategory.NEWS, "khoi hanh", null);

        verify(repository).findByStatusAndCategoryOrderByPublishedAtDesc(BlogPostStatus.PUBLISHED, BlogPostCategory.NEWS);
        assertEquals(1, result.size());
    }

    @Test
    void publishThrowsWhenPostMissing() {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.empty());

        AppException error = assertThrows(AppException.class, () -> service.publish(id));

        assertEquals("BLOG_POST_NOT_FOUND", error.getCode());
    }

    @Test
    void publishedListFiltersKeywordWithoutExposingOtherStatuses() {
        BlogPost matching = post(BlogPostStatus.PUBLISHED);
        matching.setTitle("Thông báo lịch khởi hành");
        matching.setExcerpt("Cập nhật cho nhà trường");
        matching.setPublishedAt(Instant.now());
        when(repository.findByStatusOrderByPublishedAtDesc(BlogPostStatus.PUBLISHED))
                .thenReturn(List.of(matching));

        assertEquals(1, service.findPublished(null, "khởi hành", null).size());
        assertEquals(1, service.findPublished(null, "khoi hanh", null).size());
        assertEquals(1, service.findPublished(null, "THONG BAO", null).size());
        assertEquals(0, service.findPublished(null, "không tồn tại", null).size());
    }

    private UpsertBlogPostRequest request(String title) {
        return new UpsertBlogPostRequest(title, "Tóm tắt bài viết", "<p>Nội dung bài viết an toàn.</p>",
                "/api/v1/public/blog-media/" + UUID.randomUUID(), BlogPostCategory.NEWS, List.of());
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
