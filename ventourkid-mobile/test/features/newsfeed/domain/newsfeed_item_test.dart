import 'package:flutter_test/flutter_test.dart';
import 'package:ventourkid_mobile/features/newsfeed/domain/entities/newsfeed_item.dart';

void main() {
  test('parses blog cover image aliases from API response', () {
    final post = BlogPostPreview.fromJson({
      'id': 'post-1',
      'slug': 'summer-trip',
      'title': 'Summer Trip',
      'cover_image_url':
          '/api/v1/public/blog-media/11111111-1111-1111-1111-111111111111',
      'author_name': 'VentourKids',
      'published_at': '2026-08-02T10:15:00Z',
    });

    expect(post.coverImageUrl, startsWith('/api/v1/public/blog-media/'));
    expect(post.authorName, 'VentourKids');
    expect(post.publishedAt, DateTime.parse('2026-08-02T10:15:00Z'));

    final feedItem = post.toFeedItem();
    expect(feedItem.kind, NewsfeedItemKind.blog);
    expect(feedItem.imageUrl, post.coverImageUrl);
  });
}
