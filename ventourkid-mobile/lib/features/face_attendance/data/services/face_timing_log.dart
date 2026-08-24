import 'package:flutter/foundation.dart';

/// Diagnostic-only capture-timing logger (KTBMS-FACE-IMP-007 follow-up: find where the "stable
/// face -> result shown" latency actually goes).
///
/// Printing each checkpoint the instant it happens (the previous approach) scatters a single
/// capture's timeline across dozens of unrelated native camera/CameraX/ML-Kit log lines that fire
/// in the real-time gaps between our checkpoints — those are the exact async operations we're
/// timing, so there's no way to avoid the interleaving by timing differently. Instead, every stage
/// across the whole pipeline (live_face_capture_panel.dart, mobile_face_embedding_service.dart,
/// face_attendance_page.dart) calls [mark] to buffer a line; nothing is printed yet. Once the
/// capture's pipeline reaches its true end (success or failure), the caller calls [flush], which
/// joins every buffered line for that capture into ONE multi-line debugPrint call — guaranteed to
/// land as one contiguous block in the log, however much unrelated logging happens in between.
///
/// Captures are correlated by [stableDetectedAt] (the same DateTime already threaded through the
/// whole capture flow for elapsed-time display) — this must be a shared, non-library-private
/// utility (unlike the rest of this diagnostic) specifically because the buffer has to be visible
/// to, and accumulate across, all 3 files above.
class FaceTimingLog {
  FaceTimingLog._();

  static final Map<int, _CaptureTimeline> _timelines = {};

  static int _tagFor(DateTime stableDetectedAt) =>
      stableDetectedAt.millisecondsSinceEpoch % 100000;

  /// Buffers a checkpoint for the capture identified by [stableDetectedAt]. Safe to call from any
  /// of the 3 files above, in any order — nothing is printed until [flush].
  static void mark(DateTime stableDetectedAt, String stage) {
    final tag = _tagFor(stableDetectedAt);
    final timeline = _timelines.putIfAbsent(
      tag,
      () => _CaptureTimeline(stableDetectedAt),
    );
    timeline.mark(stage);
  }

  /// Prints the whole buffered timeline for [stableDetectedAt] as one block and discards it. Call
  /// exactly once per capture, at its true terminal point (e.g. a `finally` block) so this fires
  /// on both success and failure — otherwise that capture's lines never print and the entry leaks.
  static void flush(DateTime stableDetectedAt) {
    final tag = _tagFor(stableDetectedAt);
    final timeline = _timelines.remove(tag);
    if (timeline == null) return;
    debugPrint(timeline.render(tag));
  }
}

class _CaptureTimeline {
  _CaptureTimeline(this.start);

  final DateTime start;
  final List<String> _lines = [];

  void mark(String stage) {
    final elapsedMs = DateTime.now().difference(start).inMilliseconds;
    _lines.add('  +${elapsedMs}ms — $stage');
  }

  String render(int tag) => '[FaceTiming #$tag]\n${_lines.join('\n')}';
}
