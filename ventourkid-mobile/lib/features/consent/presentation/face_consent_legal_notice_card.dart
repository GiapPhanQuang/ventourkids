import 'package:flutter/material.dart';

import '../../../shared/theme/app_theme.dart';
import '../../../shared/widgets/parent_ui.dart';
import '../domain/face_consent_notice.dart';

class FaceConsentLegalNoticeCard extends StatelessWidget {
  const FaceConsentLegalNoticeCard({
    super.key,
    this.snapshotText,
    this.faceAuthorized = false,
    this.attestedGuardian = false,
    this.attestedRead = false,
    this.attestedChild = false,
    this.onFaceAuthorizedChanged,
    this.onAttestationChanged,
  });

  final String? snapshotText;
  final bool faceAuthorized;
  final bool attestedGuardian;
  final bool attestedRead;
  final bool attestedChild;
  final ValueChanged<bool>? onFaceAuthorizedChanged;
  final void Function(String id, bool value)? onAttestationChanged;

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    final structured = FaceConsentNotice.shouldRenderStructured(snapshotText);
    return ParentCard(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            'Điểm danh khuôn mặt (tùy chọn)',
            style: textTheme.titleMedium?.copyWith(fontWeight: FontWeight.w800),
          ),
          const SizedBox(height: 8),
          ConstrainedBox(
            constraints: const BoxConstraints(maxHeight: 280),
            child: SingleChildScrollView(
              child: structured
                  ? _StructuredNotice(textTheme: textTheme)
                  : Text(
                      snapshotText ?? '',
                      style: textTheme.bodyMedium?.copyWith(
                        color: AppTheme.onSurfaceVariant,
                        height: 1.45,
                      ),
                    ),
            ),
          ),
          const SizedBox(height: 8),
          SwitchListTile(
            contentPadding: EdgeInsets.zero,
            value: faceAuthorized,
            onChanged: onFaceAuthorizedChanged,
            activeThumbColor: Colors.white,
            activeTrackColor: AppTheme.primary,
            title: const Text(
              'Tôi đồng ý xử lý dữ liệu khuôn mặt của trẻ',
              style: TextStyle(fontWeight: FontWeight.w700),
            ),
            subtitle: const Text(
              'Tắt = không đồng ý. Giáo viên sẽ điểm danh thủ công.',
            ),
          ),
          if (faceAuthorized) ...[
            const Divider(),
            Text(
              '6. Cam kết và xác nhận từ phụ huynh',
              style: textTheme.titleSmall?.copyWith(fontWeight: FontWeight.w800),
            ),
            CheckboxListTile(
              contentPadding: EdgeInsets.zero,
              value: attestedGuardian,
              onChanged: (value) =>
                  onAttestationChanged?.call('guardian', value ?? false),
              controlAffinity: ListTileControlAffinity.leading,
              title: Text(FaceConsentNotice.attestations[0].label),
            ),
            CheckboxListTile(
              contentPadding: EdgeInsets.zero,
              value: attestedRead,
              onChanged: (value) =>
                  onAttestationChanged?.call('read', value ?? false),
              controlAffinity: ListTileControlAffinity.leading,
              title: Text(FaceConsentNotice.attestations[1].label),
            ),
            CheckboxListTile(
              contentPadding: EdgeInsets.zero,
              value: attestedChild,
              onChanged: (value) =>
                  onAttestationChanged?.call('child', value ?? false),
              controlAffinity: ListTileControlAffinity.leading,
              title: Text(FaceConsentNotice.attestations[2].label),
            ),
          ],
        ],
      ),
    );
  }
}

class _StructuredNotice extends StatelessWidget {
  const _StructuredNotice({required this.textTheme});

  final TextTheme textTheme;

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          FaceConsentNotice.legalBasis,
          style: textTheme.bodyMedium?.copyWith(
            color: AppTheme.onSurfaceVariant,
            height: 1.45,
          ),
        ),
        for (final section in FaceConsentNotice.sections) ...[
          const SizedBox(height: 12),
          Text(
            section.title,
            style: textTheme.titleSmall?.copyWith(fontWeight: FontWeight.w800),
          ),
          for (final paragraph in section.paragraphs) ...[
            const SizedBox(height: 4),
            Text(
              paragraph,
              style: textTheme.bodyMedium?.copyWith(
                color: AppTheme.onSurfaceVariant,
                height: 1.45,
              ),
            ),
          ],
          for (final bullet in section.bullets) ...[
            const SizedBox(height: 4),
            Text(
              '• $bullet',
              style: textTheme.bodyMedium?.copyWith(
                color: AppTheme.onSurfaceVariant,
                height: 1.45,
              ),
            ),
          ],
          if (section.after != null) ...[
            const SizedBox(height: 4),
            Text(
              section.after!,
              style: textTheme.bodyMedium?.copyWith(
                color: AppTheme.onSurfaceVariant,
                height: 1.45,
              ),
            ),
          ],
        ],
      ],
    );
  }
}
