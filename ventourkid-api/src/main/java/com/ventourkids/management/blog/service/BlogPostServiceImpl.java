package com.ventourkids.management.blog.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.identity.AccountDisplayNameResolver;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.management.blog.dto.BlogCommentResponse;
import com.ventourkids.management.blog.dto.BlogInteractionResponse;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class BlogPostServiceImpl implements BlogPostService {
    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
    private static final Pattern NON_SLUG = Pattern.compile("[^a-z0-9]+");

    private final BlogPostRepository blogPostRepository;
    private final AccountRepository accountRepository;
    private final BlogHtmlSanitizer blogHtmlSanitizer;
    private final AccountDisplayNameResolver accountDisplayNameResolver;

    public BlogPostServiceImpl(
            BlogPostRepository blogPostRepository,
            AccountRepository accountRepository,
            BlogHtmlSanitizer blogHtmlSanitizer,
            AccountDisplayNameResolver accountDisplayNameResolver) {
        this.blogPostRepository = blogPostRepository;
        this.accountRepository = accountRepository;
        this.blogHtmlSanitizer = blogHtmlSanitizer;
        this.accountDisplayNameResolver = accountDisplayNameResolver;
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

    @Override
    @Transactional(readOnly = true)
    public List<BlogPostResponse> findPublished(BlogPostCategory category, String keyword, UUID viewerAccountId) {
        List<BlogPost> posts = category == null
                ? blogPostRepository.findByStatusOrderByPublishedAtDesc(BlogPostStatus.PUBLISHED)
                : blogPostRepository.findByStatusAndCategoryOrderByPublishedAtDesc(
                        BlogPostStatus.PUBLISHED, category);
        return posts.stream()
                .filter(post -> matchesKeyword(post, keyword))
                .map(post -> toResponse(post, viewerAccountId))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public BlogPostResponse findPublishedBySlug(String slug, UUID viewerAccountId) {
        BlogPost post = blogPostRepository.findBySlugAndStatus(slug, BlogPostStatus.PUBLISHED)
                .orElseThrow(() -> new AppException("BLOG_POST_NOT_FOUND", "Blog post not found",
                        HttpStatus.NOT_FOUND));
        return toResponse(post, viewerAccountId);
    }

    @Override
    @Transactional
    public BlogPostResponse toggleLike(UUID postId, UUID actorId) {
        BlogPost post = getPublishedOrThrow(postId);
        Map<String, Object> interactions = mutableInteractions(post);
        List<Map<String, Object>> likes = new ArrayList<>(objectList(interactions.get("likes")));
        // Bỏ đúng lượt thích của account này nếu đã có, ngược lại thêm mới:
        // likeCount là số account, không phải cờ bật/tắt trên bài viết.
        boolean removed = likes.removeIf(like -> actorId.equals(uuid(like.get("accountId"))));
        if (!removed) {
            Map<String, Object> like = new LinkedHashMap<>();
            like.put("accountId", actorId.toString());
            like.put("likedAt", Instant.now().toString());
            likes.add(like);
        }
        interactions.put("likes", likes);
        post.setInteractions(interactions);
        return toResponse(blogPostRepository.save(post), actorId);
    }

    @Override
    @Transactional
    public BlogPostResponse addComment(UUID postId, UUID actorId, String content) {
        BlogPost post = getPublishedOrThrow(postId);
        String trimmed = content == null ? "" : content.trim();
        if (trimmed.isEmpty()) {
            throw new AppException("BLOG_COMMENT_EMPTY", "Comment content is required", HttpStatus.BAD_REQUEST);
        }
        if (trimmed.length() > 1000) {
            throw new AppException("BLOG_COMMENT_TOO_LONG", "Comment must not exceed 1000 characters",
                    HttpStatus.BAD_REQUEST);
        }

        Map<String, Object> interactions = mutableInteractions(post);
        List<Map<String, Object>> comments = new ArrayList<>(objectList(interactions.get("comments")));
        Map<String, Object> comment = new LinkedHashMap<>();
        comment.put("id", UUID.randomUUID().toString());
        comment.put("accountId", actorId.toString());
        comment.put("authorName", accountDisplayNameResolver.resolve(actorId));
        comment.put("content", trimmed);
        comment.put("createdAt", Instant.now().toString());
        comments.add(comment);
        interactions.put("comments", comments);
        post.setInteractions(interactions);
        return toResponse(blogPostRepository.save(post), actorId);
    }

    private BlogPost getPublishedOrThrow(UUID postId) {
        BlogPost post = getOrThrow(postId);
        if (post.getStatus() != BlogPostStatus.PUBLISHED) {
            throw new AppException("BLOG_POST_NOT_PUBLISHED", "Only published posts accept interactions",
                    HttpStatus.CONFLICT);
        }
        return post;
    }

    private Map<String, Object> mutableInteractions(BlogPost post) {
        return new LinkedHashMap<>(post.getInteractions() == null ? Map.of() : post.getInteractions());
    }

    private BlogInteractionResponse toInteractionResponse(BlogPost post, UUID viewerAccountId) {
        Map<String, Object> interactions = post.getInteractions() == null ? Map.of() : post.getInteractions();
        List<Map<String, Object>> likes = objectList(interactions.get("likes"));
        List<BlogCommentResponse> comments = objectList(interactions.get("comments")).stream()
                .map(this::toCommentResponse)
                .filter(comment -> comment.id() != null)
                .sorted(Comparator.comparing(BlogCommentResponse::createdAt,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        boolean likedByCurrentUser = viewerAccountId != null && likes.stream()
                .map(like -> uuid(like.get("accountId")))
                .anyMatch(viewerAccountId::equals);
        return new BlogInteractionResponse(likes.size(), comments.size(), likedByCurrentUser, comments);
    }

    private BlogCommentResponse toCommentResponse(Map<String, Object> comment) {
        return new BlogCommentResponse(
                uuid(comment.get("id")),
                uuid(comment.get("accountId")),
                string(comment.get("authorName")),
                string(comment.get("content")),
                instant(comment.get("createdAt")));
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> objectList(Object value) {
        if (!(value instanceof List<?> rawList)) {
            return List.of();
        }
        List<Map<String, Object>> items = new ArrayList<>();
        for (Object rawItem : rawList) {
            if (rawItem instanceof Map<?, ?> rawMap) {
                Map<String, Object> item = new LinkedHashMap<>();
                rawMap.forEach((key, mapValue) -> {
                    if (key != null) {
                        item.put(key.toString(), mapValue);
                    }
                });
                items.add(item);
            }
        }
        return items;
    }

    private UUID uuid(Object value) {
        if (value instanceof UUID id) {
            return id;
        }
        try {
            return value == null ? null : UUID.fromString(value.toString());
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private String string(Object value) {
        return value == null ? null : value.toString();
    }

    private Instant instant(Object value) {
        if (value instanceof Instant time) {
            return time;
        }
        try {
            return value == null ? null : Instant.parse(value.toString());
        } catch (RuntimeException exception) {
            return null;
        }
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
        return toResponse(post, null);
    }

    private BlogPostResponse toResponse(BlogPost post, UUID viewerAccountId) {
        return new BlogPostResponse(post.getId(), post.getSlug(), post.getTitle(), post.getExcerpt(),
                post.getContent(), post.getCoverImageUrl(), post.getAuthorName(), post.getCategory(),
                post.getStatus(), post.getPublishedAt(), post.getCreatedAt(), post.getUpdatedAt(),
                toInteractionResponse(post, viewerAccountId), post.getMedia());
    }
}
