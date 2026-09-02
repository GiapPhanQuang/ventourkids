import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../app/providers.dart';
import '../../../shared/theme/app_theme.dart';
import '../../../shared/widgets/app_back_leading.dart';
import '../../../shared/widgets/parent_ui.dart';
import '../domain/face_consent_notice.dart';
import 'face_consent_legal_notice_card.dart';

class PublicConsentPage extends ConsumerStatefulWidget {
  const PublicConsentPage({super.key, required this.token});
  final String token;
  @override
  ConsumerState<PublicConsentPage> createState() => _PublicConsentPageState();
}

class _PublicConsentPageState extends ConsumerState<PublicConsentPage> {
  Map<String, dynamic>? data;
  bool faceAuthorized = false;
  bool acceptedTerms = false;
  bool attestedGuardian = false;
  bool attestedRead = false;
  bool attestedChild = false;
  bool loading = true;
  bool submitting = false;
  bool done = false;
  String? error;

  bool get _faceAttested => attestedGuardian && attestedRead && attestedChild;
  bool get _canSubmit => acceptedTerms && (!faceAuthorized || _faceAttested);

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    try {
      final response = await ref
          .read(dioClientProvider)
          .dio
          .get('/v1/public/consents/${widget.token}');
      if (mounted) {
        setState(
          () => data = Map<String, dynamic>.from(response.data['data'] as Map),
        );
      }
    } catch (_) {
      if (mounted) setState(() => error = 'Link không hợp lệ hoặc đã hết hạn.');
    } finally {
      if (mounted) setState(() => loading = false);
    }
  }

  void _setFaceAuthorized(bool value) {
    setState(() {
      faceAuthorized = value;
      if (!value) {
        attestedGuardian = false;
        attestedRead = false;
        attestedChild = false;
      }
    });
  }

  void _setAttestation(String id, bool value) {
    setState(() {
      switch (id) {
        case 'guardian':
          attestedGuardian = value;
        case 'read':
          attestedRead = value;
        case 'child':
          attestedChild = value;
      }
    });
  }

  Future<void> _submit() async {
    if (!acceptedTerms) {
      setState(() => error = 'Bạn cần chấp nhận điều khoản vận hành bắt buộc.');
      return;
    }
    if (faceAuthorized && !_faceAttested) {
      setState(
        () => error =
            'Khi đồng ý khuôn mặt, bạn cần xác nhận đủ các cam kết của phụ huynh.',
      );
      return;
    }
    setState(() {
      submitting = true;
      error = null;
    });
    try {
      await ref.read(dioClientProvider).dio.post(
        '/v1/public/consents/${widget.token}/submit',
        data: {
          'scopes': {'FACE_ATTENDANCE': faceAuthorized},
          'acceptedMandatoryTerms': true,
          'attestedLegalGuardian': faceAuthorized && attestedGuardian,
          'attestedReadFaceNotice': faceAuthorized && attestedRead,
          'attestedChildAssentIfAge7Plus': faceAuthorized && attestedChild,
        },
      );
      if (mounted) setState(() => done = true);
    } catch (_) {
      if (mounted) {
        setState(() => error = 'Không ghi nhận được phản hồi. Vui lòng thử lại.');
      }
    } finally {
      if (mounted) setState(() => submitting = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    if (loading) {
      return const Scaffold(
        backgroundColor: AppTheme.surfaceLight,
        body: Center(child: CircularProgressIndicator()),
      );
    }
    if (done) {
      return Scaffold(
        backgroundColor: AppTheme.surfaceLight,
        body: Center(
          child: Padding(
            padding: const EdgeInsets.all(24),
            child: ParentCard(
              emphasized: true,
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  ParentIconWell(
                    icon: Icons.check_circle_rounded,
                    size: 72,
                    iconSize: 40,
                    backgroundColor: const Color(0xFFD1FAE5),
                    iconColor: AppTheme.accentGreen,
                  ),
                  const SizedBox(height: 16),
                  Text(
                    'Đã ghi nhận phản hồi',
                    style: Theme.of(context).textTheme.headlineSmall?.copyWith(
                          fontWeight: FontWeight.w800,
                          color: AppTheme.onSurface,
                        ),
                  ),
                  const SizedBox(height: 8),
                  Text(
                    faceAuthorized
                        ? 'Cảm ơn bạn đã xác nhận điều khoản chuyến và đồng ý điểm danh khuôn mặt.'
                        : 'Cảm ơn bạn đã xác nhận điều khoản chuyến. Điểm danh khuôn mặt chưa được đồng ý — giáo viên sẽ điểm danh thủ công.',
                    textAlign: TextAlign.center,
                    style: Theme.of(context).textTheme.bodyMedium?.copyWith(
                          color: AppTheme.onSurfaceVariant,
                        ),
                  ),
                ],
              ),
            ),
          ),
        ),
      );
    }
    if (data == null) {
      return Scaffold(
        backgroundColor: AppTheme.surfaceLight,
        body: Center(
          child: Padding(
            padding: const EdgeInsets.all(24),
            child: ParentEmptyState(
              icon: Icons.link_off_rounded,
              title: 'Không mở được liên kết',
              description: error ?? 'Không tải được nội dung.',
            ),
          ),
        ),
      );
    }
    final descriptions = Map<String, dynamic>.from(
      data!['scopeDescriptions'] as Map? ?? {},
    );
    final mandatoryTerms =
        data!['mandatoryTourTerms']?.toString() ??
            FaceConsentNotice.mandatoryTourTerms;
    return ParentPageScaffold(
      title: 'Đồng thuận dữ liệu',
      leading: buildAppBackLeading(context),
      body: ListView(
        padding: const EdgeInsets.fromLTRB(16, 20, 16, 32),
        children: [
          ParentCard(
            emphasized: true,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  data!['title']?.toString() ??
                      'Đồng thuận dữ liệu chuyến đi',
                  style: Theme.of(context).textTheme.titleLarge?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                ),
                const SizedBox(height: 8),
                ParentStatusChip(
                  label: '${data!['studentName']} · ${data!['tourName']}',
                  color: AppTheme.primary,
                  icon: Icons.child_care_outlined,
                ),
                const SizedBox(height: 12),
                Text(
                  data!['noticeText']?.toString() ?? '',
                  style: Theme.of(context).textTheme.bodyMedium?.copyWith(
                        color: AppTheme.onSurfaceVariant,
                        height: 1.45,
                      ),
                ),
              ],
            ),
          ),
          const SizedBox(height: 16),
          ParentCard(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  'Điều khoản vận hành bắt buộc',
                  style: Theme.of(context).textTheme.titleMedium?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                ),
                const SizedBox(height: 8),
                Text(
                  mandatoryTerms,
                  style: Theme.of(context).textTheme.bodyMedium?.copyWith(
                        color: AppTheme.onSurfaceVariant,
                        height: 1.45,
                      ),
                ),
                CheckboxListTile(
                  contentPadding: EdgeInsets.zero,
                  value: acceptedTerms,
                  onChanged: (value) =>
                      setState(() => acceptedTerms = value ?? false),
                  controlAffinity: ListTileControlAffinity.leading,
                  title: const Text(
                    'Tôi chấp nhận điều khoản GPS điện thoại HDV / media nội bộ.',
                    style: TextStyle(fontWeight: FontWeight.w600),
                  ),
                ),
              ],
            ),
          ),
          const SizedBox(height: 12),
          FaceConsentLegalNoticeCard(
            snapshotText: descriptions['FACE_ATTENDANCE']?.toString(),
            faceAuthorized: faceAuthorized,
            attestedGuardian: attestedGuardian,
            attestedRead: attestedRead,
            attestedChild: attestedChild,
            onFaceAuthorizedChanged: _setFaceAuthorized,
            onAttestationChanged: _setAttestation,
          ),
          if (error != null) ...[
            const SizedBox(height: 12),
            ParentBanner(
              text: error!,
              tone: ParentBannerTone.danger,
              icon: Icons.error_outline,
            ),
          ],
          const SizedBox(height: 16),
          FilledButton(
            onPressed: !_canSubmit || submitting ? null : _submit,
            child: Text(submitting ? 'Đang xác nhận…' : 'Xác nhận phản hồi'),
          ),
        ],
      ),
    );
  }
}
