import 'dart:convert';

class NewsfeedComment {
  const NewsfeedComment({
    required this.id,
    required this.authorLabel,
    required this.text,
    required this.createdAt,
  });

  final String id;
  final String authorLabel;
  final String text;
  final DateTime createdAt;

  factory NewsfeedComment.fromJson(Map<String, dynamic> json) {
    return NewsfeedComment(
      id: json['id']?.toString() ?? '',
      authorLabel: json['authorLabel']?.toString() ?? 'Bạn',
      text: json['text']?.toString() ?? '',
      createdAt:
          DateTime.tryParse(json['createdAt']?.toString() ?? '') ??
          DateTime.now(),
    );
  }

  Map<String, dynamic> toJson() {
    return {
      'id': id,
      'authorLabel': authorLabel,
      'text': text,
      'createdAt': createdAt.toUtc().toIso8601String(),
    };
  }
}

class NewsfeedItemMetadata {
  const NewsfeedItemMetadata({
    this.liked = false,
    this.likeCount = 0,
    this.shareCount = 0,
    this.comments = const [],
    this.updatedAt,
  });

  final bool liked;
  final int likeCount;
  final int shareCount;
  final List<NewsfeedComment> comments;
  final DateTime? updatedAt;

  int get commentCount => comments.length;

  NewsfeedItemMetadata copyWith({
    bool? liked,
    int? likeCount,
    int? shareCount,
    List<NewsfeedComment>? comments,
    DateTime? updatedAt,
  }) {
    return NewsfeedItemMetadata(
      liked: liked ?? this.liked,
      likeCount: likeCount ?? this.likeCount,
      shareCount: shareCount ?? this.shareCount,
      comments: comments ?? this.comments,
      updatedAt: updatedAt ?? this.updatedAt,
    );
  }

  factory NewsfeedItemMetadata.fromJson(Map<String, dynamic> json) {
    final commentsJson = json['comments'];
    return NewsfeedItemMetadata(
      liked: json['liked'] == true,
      likeCount: int.tryParse(json['likeCount']?.toString() ?? '') ?? 0,
      shareCount: int.tryParse(json['shareCount']?.toString() ?? '') ?? 0,
      updatedAt: DateTime.tryParse(json['updatedAt']?.toString() ?? ''),
      comments: commentsJson is List
          ? commentsJson
                .whereType<Map<String, dynamic>>()
                .map(NewsfeedComment.fromJson)
                .where((comment) => comment.text.trim().isNotEmpty)
                .toList()
          : const [],
    );
  }

  Map<String, dynamic> toJson() {
    return {
      'liked': liked,
      'likeCount': likeCount,
      'shareCount': shareCount,
      'comments': comments.map((comment) => comment.toJson()).toList(),
      'updatedAt': (updatedAt ?? DateTime.now()).toUtc().toIso8601String(),
    };
  }

  static Map<String, NewsfeedItemMetadata> decodeMap(String? raw) {
    if (raw == null || raw.isEmpty) return const {};
    final decoded = jsonDecode(raw);
    if (decoded is! Map) return const {};
    return decoded.map((key, value) {
      final metadata = value is Map<String, dynamic>
          ? NewsfeedItemMetadata.fromJson(value)
          : const NewsfeedItemMetadata();
      return MapEntry(key.toString(), metadata);
    });
  }

  static String encodeMap(Map<String, NewsfeedItemMetadata> metadata) {
    return jsonEncode(
      metadata.map((key, value) => MapEntry(key, value.toJson())),
    );
  }
}
