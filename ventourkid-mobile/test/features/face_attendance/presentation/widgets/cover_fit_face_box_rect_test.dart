import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ventourkid_mobile/features/face_attendance/presentation/widgets/live_face_capture_panel.dart';

void main() {
  group('coverFitFaceBoxRect', () {
    test('maps fraction linearly onto the container when imageAspectRatio is unknown (old behavior)', () {
      final rect = coverFitFaceBoxRect(
        fraction: const Rect.fromLTWH(0.25, 0.25, 0.5, 0.5),
        mirror: false,
        containerWidth: 200,
        containerHeight: 300,
      );

      expect(rect.left, closeTo(50, 0.001));
      expect(rect.top, closeTo(75, 0.001));
      expect(rect.width, closeTo(100, 0.001));
      expect(rect.height, closeTo(150, 0.001));
    });

    test(
      'compensates for a BoxFit.cover crop when the source image is narrower than the container '
      '(portrait camera preview narrower than the fixed 3:4 panel — the actual stretch bug case)',
      () {
        // A 9:16 camera preview shown inside a 3:4 (300x400) panel: BoxFit.cover fills the width
        // exactly and crops top/bottom (image scales to 300x533.33, centered — see derivation in
        // coverFitFaceBoxRect's doc comment).
        final rect = coverFitFaceBoxRect(
          fraction: const Rect.fromLTWH(0.4, 0.4, 0.2, 0.2),
          mirror: false,
          containerWidth: 300,
          containerHeight: 400,
          imageAspectRatio: 9 / 16,
        );

        expect(rect.left, closeTo(120, 0.01));
        expect(rect.top, closeTo(146.667, 0.01));
        expect(rect.width, closeTo(60, 0.01));
        expect(rect.height, closeTo(106.667, 0.01));
        // A face fraction centered at (0.5, 0.5) in the source image must still land on the
        // container's vertical center after the crop — this is the actual regression check: with
        // the old direct-linear mapping (no crop compensation), this would have drifted off-center.
        expect((rect.top + rect.height / 2), closeTo(200, 0.01));
      },
    );

    test(
      'compensates for a BoxFit.cover crop when the source image is wider than the container '
      '(crops left/right instead of top/bottom)',
      () {
        // A roughly-square (1:1) preview inside the same 300x400 panel: cover fills the height
        // exactly (400) and overflows width (400), cropping left/right symmetrically.
        final rect = coverFitFaceBoxRect(
          fraction: const Rect.fromLTWH(0.5, 0.5, 0.1, 0.1),
          mirror: false,
          containerWidth: 300,
          containerHeight: 400,
          imageAspectRatio: 1,
        );

        // offsetX = (300 - 400) / 2 = -50
        expect(rect.left, closeTo(0.5 * 400 - 50, 0.01));
        expect(rect.top, closeTo(0.5 * 400, 0.01));
      },
    );

    test('clamps a box that falls partly outside the visible (cropped) area to the container bounds', () {
      final rect = coverFitFaceBoxRect(
        fraction: const Rect.fromLTWH(0.4, 0.0, 0.2, 0.2),
        mirror: false,
        containerWidth: 300,
        containerHeight: 400,
        imageAspectRatio: 9 / 16,
      );

      // Without clamping this would be negative (0*533.33 - 66.67) — the top of the source image
      // is entirely in the cropped-off region for this aspect ratio.
      expect(rect.top, 0);
    });

    test('mirror flips the box horizontally within the container, independent of cropping', () {
      final rect = coverFitFaceBoxRect(
        fraction: const Rect.fromLTWH(0.1, 0.2, 0.3, 0.4),
        mirror: true,
        containerWidth: 300,
        containerHeight: 400,
      );

      // mirror maps left = 1 - fraction.right = 1 - 0.4 = 0.6
      expect(rect.left, closeTo(180, 0.01));
      expect(rect.width, closeTo(90, 0.01));
    });
  });
}
