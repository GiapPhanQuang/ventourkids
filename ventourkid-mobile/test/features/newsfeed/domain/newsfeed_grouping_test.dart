import 'package:flutter_test/flutter_test.dart';
import 'package:ventourkid_mobile/features/media/domain/entities/tour_media_item.dart';
import 'package:ventourkid_mobile/features/newsfeed/domain/entities/newsfeed_item.dart';

TourMediaItem _media({
  required String id,
  String? groupId,
  String mediaType = 'IMAGE',
  String? caption,
  String? studentName,
  DateTime? createdAt,
}) {
  return TourMediaItem(
    id: id,
    tourId: 'tour-1',
    groupId: groupId,
    fileUrl: 'https://cdn.example/$id.jpg',
    mediaType: mediaType,
    status: 'APPROVED',
    faceProcessingStatus: 'COMPLETED',
    createdAt: createdAt ?? DateTime.utc(2026, 8, 3, 10),
    caption: caption,
    faceMatches: studentName == null
        ? const []
        : [
            TourMediaFaceMatch(
              studentId: 'hs-1',
              studentDisplayName: studentName,
              confidence: 0.9,
              matchStatus: 'MATCHED',
            ),
          ],
    interactions: const TourMediaInteractions(
      likeCount: 0,
      commentCount: 0,
      likedByCurrentUser: false,
      comments: [],
    ),
  );
}

void main() {
  test('media cùng group_id gộp thành một bài đăng', () {
    final posts = NewsfeedItem.fromMediaGrouped([
      _media(id: 'a', groupId: 'g1', caption: 'Buổi sáng ở Bát Tràng'),
      _media(id: 'b', groupId: 'g1'),
      _media(id: 'c', groupId: 'g1', mediaType: 'VIDEO'),
    ]);

    expect(posts, hasLength(1));
    expect(posts.single.mediaAttachments, hasLength(3));
    expect(posts.single.title, 'Buổi sáng ở Bát Tràng');
  });

  test('media khác group_id vẫn là các bài đăng riêng', () {
    final posts = NewsfeedItem.fromMediaGrouped([
      _media(id: 'a', groupId: 'g1'),
      _media(id: 'b', groupId: 'g2'),
    ]);

    expect(posts, hasLength(2));
    expect(posts.every((post) => post.mediaAttachments.length == 1), isTrue);
  });

  test('media cũ không có group_id thì mỗi ảnh một bài, không bị gộp nhầm', () {
    final posts = NewsfeedItem.fromMediaGrouped([
      _media(id: 'a'),
      _media(id: 'b'),
    ]);

    expect(posts, hasLength(2));
  });

  test('bài gộp gom tên học sinh của mọi ảnh, không lặp', () {
    final posts = NewsfeedItem.fromMediaGrouped([
      _media(id: 'a', groupId: 'g1', studentName: 'Phan Quang Giáp'),
      _media(id: 'b', groupId: 'g1', studentName: 'Đào Hoàng'),
      _media(id: 'c', groupId: 'g1', studentName: 'Phan Quang Giáp'),
    ]);

    expect(posts.single.subtitle, 'Phan Quang Giáp, Đào Hoàng');
  });

  test('bài mới nhất đứng trước', () {
    final posts = NewsfeedItem.fromMediaGrouped([
      _media(id: 'cu', groupId: 'g1', createdAt: DateTime.utc(2026, 8, 1)),
      _media(id: 'moi', groupId: 'g2', createdAt: DateTime.utc(2026, 8, 3)),
    ]);

    expect(posts.first.mediaAttachments.single.id, 'moi');
  });
}
