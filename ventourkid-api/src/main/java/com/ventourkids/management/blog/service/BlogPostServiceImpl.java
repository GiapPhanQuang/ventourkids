package com.ventourkids.management.blog.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.management.blog.dto.BlogPostResponse;
import com.ventourkids.management.blog.dto.UpsertBlogPostRequest;
import com.ventourkids.management.blog.entity.BlogPost;
import com.ventourkids.management.blog.entity.BlogPostCategory;
import com.ventourkids.management.blog.entity.BlogPostStatus;
import com.ventourkids.management.blog.repository.BlogPostRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.text.Normalizer;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class BlogPostServiceImpl implements BlogPostService {
    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
    private static final Pattern NON_SLUG = Pattern.compile("[^a-z0-9]+");

    private final BlogPostRepository blogPostRepository;
    private final AccountRepository accountRepository;
    private final BlogHtmlSanitizer blogHtmlSanitizer;

    public BlogPostServiceImpl(
            BlogPostRepository blogPostRepository,
            AccountRepository accountRepository,
            BlogHtmlSanitizer blogHtmlSanitizer) {
        this.blogPostRepository = blogPostRepository;
        this.accountRepository = accountRepository;
        this.blogHtmlSanitizer = blogHtmlSanitizer;
    }

    @Override
    @Transactional
    public BlogPostResponse create(UpsertBlogPostRequest request, UUID actorId) {
        Account author = accountRepository.findById(actorId)
                .orElseThrow(() -> new AppException("BLOG_AUTHOR_NOT_FOUND", "Author account not found",
                        HttpStatus.NOT_FOUND));
        BlogPost post = new BlogPost();
        post.setSlug(nextSlug(request.title()));
        post.setAuthorId(actorId);
        post.setAuthorName(StringUtils.hasText(author.getFullName()) ? author.getFullName() : "VentourKids");
        post.setStatus(BlogPostStatus.DRAFT);
        apply(post, request);
        return toResponse(blogPostRepository.save(post));
    }

    @Override
    @Transactional
    public BlogPostResponse update(UUID id, UpsertBlogPostRequest request) {
        BlogPost post = getOrThrow(id);
        if (post.getStatus() == BlogPostStatus.ARCHIVED) {
            throw new AppException("BLOG_ARCHIVED_READ_ONLY", "Archived posts cannot be edited",
                    HttpStatus.CONFLICT);
        }
        apply(post, request);
        return toResponse(blogPostRepository.save(post));
    }

    @Override
    @Transactional
    public BlogPostResponse publish(UUID id) {
        BlogPost post = getOrThrow(id);
        if (post.getStatus() == BlogPostStatus.PUBLISHED) {
            throw new AppException("BLOG_ALREADY_PUBLISHED", "Post is already published", HttpStatus.CONFLICT);
        }
        post.setStatus(BlogPostStatus.PUBLISHED);
        post.setPublishedAt(Instant.now());
        return toResponse(blogPostRepository.save(post));
    }

    @Override
    @Transactional
    public BlogPostResponse archive(UUID id) {
        BlogPost post = getOrThrow(id);
        if (post.getStatus() == BlogPostStatus.ARCHIVED) {
            throw new AppException("BLOG_ALREADY_ARCHIVED", "Post is already archived", HttpStatus.CONFLICT);
        }
        post.setStatus(BlogPostStatus.ARCHIVED);
        return toResponse(blogPostRepository.save(post));
    }

    @Override
    @Transactional(readOnly = true)
    public BlogPostResponse findAdminById(UUID id) {
        return toResponse(getOrThrow(id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<BlogPostResponse> findAdmin(BlogPostStatus status, String keyword) {
        return blogPostRepository.findAllByOrderByUpdatedAtDesc().stream()
                .filter(post -> status == null || post.getStatus() == status)
                .filter(post -> matchesKeyword(post, keyword))
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<BlogPostResponse> findPublished(BlogPostCategory category, String keyword) {
        List<BlogPost> posts = category == null
                ? blogPostRepository.findByStatusOrderByPublishedAtDesc(BlogPostStatus.PUBLISHED)
                : blogPostRepository.findByStatusAndCategoryOrderByPublishedAtDesc(
                        BlogPostStatus.PUBLISHED, category);
        return posts.stream()
                .filter(post -> matchesKeyword(post, keyword))
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public BlogPostResponse findPublishedBySlug(String slug) {
        BlogPost post = blogPostRepository.findBySlugAndStatus(slug, BlogPostStatus.PUBLISHED)
                .orElseThrow(() -> new AppException("BLOG_POST_NOT_FOUND", "Blog post not found",
                        HttpStatus.NOT_FOUND));
        return toResponse(post);
    }

    private BlogPost getOrThrow(UUID id) {
        return blogPostRepository.findById(id)
                .orElseThrow(() -> new AppException("BLOG_POST_NOT_FOUND", "Blog post not found",
                        HttpStatus.NOT_FOUND));
    }

    private void apply(BlogPost post, UpsertBlogPostRequest request) {
        post.setTitle(request.title().trim());
        post.setExcerpt(request.excerpt().trim());
        post.setContent(blogHtmlSanitizer.sanitize(request.content()));
        post.setCoverImageUrl(StringUtils.hasText(request.coverImageUrl()) ? request.coverImageUrl().trim() : null);
        post.setCategory(request.category());
        if (request.media() != null) {
            post.setMedia(request.media());
        }
    }

    private boolean matchesKeyword(BlogPost post, String keyword) {
        if (!StringUtils.hasText(keyword)) {
            return true;
        }
        String normalizedKeyword = foldVietnamese(keyword);
        return foldVietnamese(post.getTitle()).contains(normalizedKeyword)
                || foldVietnamese(post.getExcerpt()).contains(normalizedKeyword);
    }

    /**
     * Case-insensitive, accent-insensitive fold for Vietnamese search
     * (e.g. "hanh trinh" matches "Hành trình").
     */
    private String foldVietnamese(String value) {
        if (value == null) {
            return "";
        }
        String folded = value.trim().toLowerCase(Locale.ROOT)
                .replace('đ', 'd')
                .replace('Đ', 'd');
        folded = Normalizer.normalize(folded, Normalizer.Form.NFD);
        return DIACRITICS.matcher(folded).replaceAll("");
    }

    private String nextSlug(String title) {
        String base = foldVietnamese(title);
        base = NON_SLUG.matcher(base).replaceAll("-").replaceAll("(^-|-$)", "");
        if (base.isBlank()) {
            base = "bai-viet";
        }
        if (base.length() > 160) {
            base = base.substring(0, 160).replaceAll("-+$", "");
        }
        String candidate = base;
        int suffix = 2;
        while (blogPostRepository.existsBySlug(candidate)) {
            candidate = base + "-" + suffix++;
        }
        return candidate;
    }

    private BlogPostResponse toResponse(BlogPost post) {
        return new BlogPostResponse(post.getId(), post.getSlug(), post.getTitle(), post.getExcerpt(),
                post.getContent(), post.getCoverImageUrl(), post.getAuthorName(), post.getCategory(),
                post.getStatus(), post.getPublishedAt(), post.getCreatedAt(), post.getUpdatedAt(),
                post.getMedia());
    }
}
