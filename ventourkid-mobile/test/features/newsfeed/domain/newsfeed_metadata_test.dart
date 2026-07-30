import 'package:flutter_test/flutter_test.dart';
import 'package:ventourkid_mobile/features/newsfeed/domain/entities/newsfeed_metadata.dart';

void main() {
  test('encodes and decodes newsfeed interaction metadata', () {
    final metadata = {
      'blog-post-1': NewsfeedItemMetadata(
        liked: true,
        likeCount: 3,
        shareCount: 2,
        updatedAt: DateTime.utc(2026, 7, 30, 8),
        comments: [
          NewsfeedComment(
            id: 'comment-1',
            authorLabel: 'Phụ huynh',
            text: 'Bài viết hữu ích.',
            createdAt: DateTime.utc(2026, 7, 30, 8, 10),
          ),
        ],
      ),
    };

    final encoded = NewsfeedItemMetadata.encodeMap(metadata);
    final decoded = NewsfeedItemMetadata.decodeMap(encoded);

    expect(decoded['blog-post-1']?.liked, isTrue);
    expect(decoded['blog-post-1']?.likeCount, 3);
    expect(decoded['blog-post-1']?.shareCount, 2);
    expect(decoded['blog-post-1']?.comments.single.authorLabel, 'Phụ huynh');
    expect(decoded['blog-post-1']?.comments.single.text, 'Bài viết hữu ích.');
  });
}
