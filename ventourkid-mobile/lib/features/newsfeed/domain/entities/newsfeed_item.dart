import '../../../media/domain/entities/tour_media_item.dart';

enum NewsfeedItemKind { media, blog }

class NewsfeedItem {
  const NewsfeedItem({
    required this.id,
    required this.kind,
    required this.title,
    required this.publishedAt,
    this.subtitle,
    this.body,
    this.imageUrl,
    this.mediaType,
    this.slug,
    this.category,
  });

  final String id;
  final NewsfeedItemKind kind;
  final String title;
  final String? subtitle;
  final String? body;
  final String? imageUrl;
  final String? mediaType;
  final String? slug;
  final String? category;
  final DateTime? publishedAt;

  factory NewsfeedItem.fromMedia(TourMediaItem media) {
    final caption = media.caption?.trim();
    final isVideo = media.mediaType.toUpperCase() == 'VIDEO';
    final bestMatch = media.faceMatches.isEmpty
        ? null
        : media.faceMatches.first;
    return NewsfeedItem(
      id: 'media-${media.id}',
      kind: NewsfeedItemKind.media,
      title: caption?.isNotEmpty == true
          ? caption!
          : isVideo
          ? 'Video chuyến đi'
          : 'Ảnh chuyến đi',
      subtitle: bestMatch?.studentDisplayName,
      imageUrl: media.fileUrl,
      mediaType: media.mediaType,
      publishedAt: media.createdAt,
    );
  }
}

class BlogPostPreview {
  const BlogPostPreview({
    required this.id,
    required this.slug,
    required this.title,
    this.excerpt,
    this.content,
    this.coverImageUrl,
    this.authorName,
    this.category,
    this.publishedAt,
    this.createdAt,
  });

  final String id;
  final String slug;
  final String title;
  final String? excerpt;
  final String? content;
  final String? coverImageUrl;
  final String? authorName;
  final String? category;
  final DateTime? publishedAt;
  final DateTime? createdAt;

  factory BlogPostPreview.fromJson(Map<String, dynamic> json) {
    return BlogPostPreview(
      id: json['id']?.toString() ?? '',
      slug: json['slug']?.toString() ?? '',
      title: json['title']?.toString() ?? 'Bài viết',
      excerpt: json['excerpt']?.toString(),
      content: json['content']?.toString(),
      coverImageUrl:
          json['coverImageUrl']?.toString() ??
          json['cover_image_url']?.toString() ??
          json['coverUrl']?.toString() ??
          json['cover_url']?.toString() ??
          json['coverImage']?.toString() ??
          json['cover_image']?.toString() ??
          json['thumbnailUrl']?.toString() ??
          json['thumbnail_url']?.toString() ??
          json['imageUrl']?.toString() ??
          json['image_url']?.toString() ??
          json['fileUrl']?.toString() ??
          json['file_url']?.toString(),
      authorName:
          json['authorName']?.toString() ?? json['author_name']?.toString(),
      category: json['category']?.toString(),
      publishedAt: DateTime.tryParse(
        json['publishedAt']?.toString() ??
            json['published_at']?.toString() ??
            '',
      ),
      createdAt: DateTime.tryParse(
        json['createdAt']?.toString() ?? json['created_at']?.toString() ?? '',
      ),
    );
  }

  NewsfeedItem toFeedItem() {
    return NewsfeedItem(
      id: 'blog-$id',
      kind: NewsfeedItemKind.blog,
      title: title,
      subtitle: authorName,
      body: excerpt?.trim().isNotEmpty == true
          ? excerpt!.trim()
          : _plainText(content),
      imageUrl: coverImageUrl,
      slug: slug,
      category: category,
      publishedAt: publishedAt ?? createdAt,
    );
  }
}

String? _plainText(String? html) {
  final value = html
      ?.replaceAll(RegExp('<[^>]+>'), ' ')
      .replaceAll(RegExp(r'\s+'), ' ')
      .trim();
  if (value == null || value.isEmpty) return null;
  return value;
}
