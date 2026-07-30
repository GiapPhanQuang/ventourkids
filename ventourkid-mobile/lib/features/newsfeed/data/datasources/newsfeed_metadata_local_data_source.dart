import 'package:shared_preferences/shared_preferences.dart';

import '../../domain/entities/newsfeed_metadata.dart';

abstract interface class NewsfeedMetadataLocalDataSource {
  Future<Map<String, NewsfeedItemMetadata>> getAll();

  Future<NewsfeedItemMetadata> get(String itemId);

  Future<NewsfeedItemMetadata> toggleLike(String itemId);

  Future<NewsfeedItemMetadata> recordShare(String itemId);

  Future<NewsfeedItemMetadata> addComment({
    required String itemId,
    required String authorLabel,
    required String text,
  });
}

class NewsfeedMetadataLocalDataSourceImpl
    implements NewsfeedMetadataLocalDataSource {
  const NewsfeedMetadataLocalDataSourceImpl();

  static const _storageKey = 'newsfeed.metadata.v1';

  @override
  Future<Map<String, NewsfeedItemMetadata>> getAll() async {
    final prefs = await SharedPreferences.getInstance();
    try {
      return NewsfeedItemMetadata.decodeMap(prefs.getString(_storageKey));
    } catch (_) {
      return const {};
    }
  }

  @override
  Future<NewsfeedItemMetadata> get(String itemId) async {
    final metadata = await getAll();
    return metadata[itemId] ?? const NewsfeedItemMetadata();
  }

  @override
  Future<NewsfeedItemMetadata> toggleLike(String itemId) async {
    final metadata = await getAll();
    final current = metadata[itemId] ?? const NewsfeedItemMetadata();
    final nextLiked = !current.liked;
    final next = current.copyWith(
      liked: nextLiked,
      likeCount: (current.likeCount + (nextLiked ? 1 : -1)).clamp(0, 1 << 31),
      updatedAt: DateTime.now(),
    );
    metadata[itemId] = next;
    await _save(metadata);
    return next;
  }

  @override
  Future<NewsfeedItemMetadata> recordShare(String itemId) async {
    final metadata = await getAll();
    final current = metadata[itemId] ?? const NewsfeedItemMetadata();
    final next = current.copyWith(
      shareCount: current.shareCount + 1,
      updatedAt: DateTime.now(),
    );
    metadata[itemId] = next;
    await _save(metadata);
    return next;
  }

  @override
  Future<NewsfeedItemMetadata> addComment({
    required String itemId,
    required String authorLabel,
    required String text,
  }) async {
    final trimmed = text.trim();
    if (trimmed.isEmpty) {
      return get(itemId);
    }
    final metadata = await getAll();
    final current = metadata[itemId] ?? const NewsfeedItemMetadata();
    final next = current.copyWith(
      comments: [
        NewsfeedComment(
          id: DateTime.now().microsecondsSinceEpoch.toString(),
          authorLabel: authorLabel,
          text: trimmed,
          createdAt: DateTime.now(),
        ),
        ...current.comments,
      ],
      updatedAt: DateTime.now(),
    );
    metadata[itemId] = next;
    await _save(metadata);
    return next;
  }

  Future<void> _save(Map<String, NewsfeedItemMetadata> metadata) async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString(
      _storageKey,
      NewsfeedItemMetadata.encodeMap(metadata),
    );
  }
}
