import 'dart:convert';

import 'package:dio/dio.dart';

import '../../../../core/network/dio_client.dart';
import '../../domain/entities/ai_chat.dart';

abstract interface class AiAssistantRemoteDataSource {
  Future<AiChatbotConfig> getConfig();

  Future<AiConversationSummary> createOrResumeConversation(String sessionId);

  Future<AiConversationDetail> getConversationBySession(String sessionId);

  Future<void> streamMessage({
    required String conversationId,
    required String question,
    void Function(String text)? onToken,
    void Function(Map<String, dynamic> data)? onDone,
  });
}

class AiAssistantRemoteDataSourceImpl implements AiAssistantRemoteDataSource {
  AiAssistantRemoteDataSourceImpl(this._dioClient);

  final DioClient _dioClient;

  @override
  Future<AiChatbotConfig> getConfig() async {
    final response = await _dioClient.dio.get<dynamic>('/v1/ai/config');
    final data = _asMap(response.data);
    final suggestions = data['suggestedQuestions'];
    return AiChatbotConfig(
      enabled: data['enabled'] as bool? ?? true,
      welcomeMessage:
          (data['welcomeMessage'] as String?)?.trim().isNotEmpty == true
          ? data['welcomeMessage'] as String
          : AiChatbotConfig.defaults.welcomeMessage,
      disclaimer: (data['disclaimer'] as String?)?.trim().isNotEmpty == true
          ? data['disclaimer'] as String
          : AiChatbotConfig.defaults.disclaimer,
      suggestedQuestions: suggestions is List && suggestions.isNotEmpty
          ? suggestions.map((e) => e.toString()).where((e) => e.isNotEmpty).toList()
          : AiChatbotConfig.defaults.suggestedQuestions,
      audienceLabel: data['audienceLabel']?.toString(),
    );
  }

  @override
  Future<AiConversationSummary> createOrResumeConversation(String sessionId) async {
    final response = await _dioClient.dio.post<dynamic>(
      '/v1/ai/conversations',
      data: {'sessionId': sessionId},
    );
    final data = _asMap(response.data);
    return AiConversationSummary(
      id: data['id']?.toString() ?? '',
      sessionId: data['sessionId']?.toString() ?? sessionId,
    );
  }

  @override
  Future<AiConversationDetail> getConversationBySession(String sessionId) async {
    final response = await _dioClient.dio.get<dynamic>(
      '/v1/ai/conversations/${Uri.encodeComponent(sessionId)}',
    );
    final data = _asMap(response.data);
    final rawMessages = data['messages'];
    final messages = <AiChatMessage>[];
    if (rawMessages is List) {
      for (final item in rawMessages) {
        final map = _asMap(item);
        final role = (map['role']?.toString() ?? 'assistant').toLowerCase();
        messages.add(
          AiChatMessage(
            id: map['id']?.toString() ?? DateTime.now().microsecondsSinceEpoch.toString(),
            role: role == 'user' ? 'user' : 'assistant',
            content: map['content']?.toString() ?? '',
          ),
        );
      }
    }
    return AiConversationDetail(
      id: data['id']?.toString() ?? '',
      sessionId: data['sessionId']?.toString() ?? sessionId,
      messages: messages,
    );
  }

  @override
  Future<void> streamMessage({
    required String conversationId,
    required String question,
    void Function(String text)? onToken,
    void Function(Map<String, dynamic> data)? onDone,
  }) async {
    final response = await _dioClient.dio.post<ResponseBody>(
      '/v1/ai/messages/stream',
      data: {
        'conversationId': conversationId,
        'question': question,
      },
      options: Options(
        responseType: ResponseType.stream,
        headers: const {
          'Accept': 'text/event-stream',
          'Accept-Language': 'vi',
          'Cache-Control': 'no-cache',
        },
        receiveTimeout: const Duration(minutes: 2),
        sendTimeout: const Duration(seconds: 30),
      ),
    );

    final body = response.data;
    if (body == null) {
      throw StateError('Không nhận được luồng phản hồi từ trợ lý AI.');
    }

    final buffer = StringBuffer();
    await for (final chunk in body.stream) {
      buffer.write(utf8.decode(chunk, allowMalformed: true));
      var content = buffer.toString();
      final boundary = content.lastIndexOf('\n\n');
      if (boundary == -1) continue;

      final complete = content.substring(0, boundary + 2);
      final remaining = content.substring(boundary + 2);
      buffer
        ..clear()
        ..write(remaining);

      for (final event in _parseSseEvents(complete)) {
        if (event.name == 'token') {
          final text = event.data is Map ? event.data['text']?.toString() : null;
          if (text != null && text.isNotEmpty) onToken?.call(text);
        } else if (event.name == 'done') {
          if (event.data is Map<String, dynamic>) {
            onDone?.call(event.data as Map<String, dynamic>);
          } else if (event.data is Map) {
            onDone?.call(Map<String, dynamic>.from(event.data as Map));
          }
        } else if (event.name == 'error') {
          final message = event.data is Map
              ? event.data['message']?.toString()
              : event.data?.toString();
          throw StateError(message ?? 'Luồng phản hồi AI gặp lỗi.');
        }
      }
    }

    final leftover = buffer.toString().trim();
    if (leftover.isNotEmpty) {
      for (final event in _parseSseEvents(leftover)) {
        if (event.name == 'done' && event.data is Map) {
          onDone?.call(Map<String, dynamic>.from(event.data as Map));
        }
      }
    }
  }

  Map<String, dynamic> _asMap(dynamic value) {
    if (value is Map<String, dynamic>) return value;
    if (value is Map) return Map<String, dynamic>.from(value);
    return const {};
  }

  List<_SseEvent> _parseSseEvents(String buffer) {
    final events = <_SseEvent>[];
    for (final block in buffer.split('\n\n')) {
      if (block.trim().isEmpty) continue;
      var eventName = 'message';
      var dataLine = '';
      for (final line in block.split('\n')) {
        if (line.startsWith('event:')) {
          eventName = line.substring('event:'.length).trim();
        } else if (line.startsWith('data:')) {
          dataLine = line.substring('data:'.length).trim();
        }
      }
      if (dataLine.isEmpty) continue;
      try {
        events.add(_SseEvent(eventName, jsonDecode(dataLine)));
      } catch (_) {
        events.add(_SseEvent(eventName, dataLine));
      }
    }
    return events;
  }
}

class _SseEvent {
  const _SseEvent(this.name, this.data);
  final String name;
  final dynamic data;
}
