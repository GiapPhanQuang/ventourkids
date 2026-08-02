import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../app/providers.dart';
import '../../../../shared/theme/app_theme.dart';
import '../../../face_attendance/presentation/views/parent_face_enroll_page.dart';
import '../../../consent/presentation/trip_consent_page.dart';
import '../../../livestream/presentation/widgets/parent_livestream_picker.dart';
import '../../domain/entities/parent_dashboard.dart';
import '../widgets/parent_link_child_flow.dart';

class ParentDashboardPage extends ConsumerWidget {
  const ParentDashboardPage({super.key});

  String? _resolveTourId(ParentDashboardData data) {
    final tourId = data.trip?.tourId;
    if (tourId == null || tourId.isEmpty) return null;
    return tourId;
  }

  Uri? _mediaTimelineUri(ParentDashboardData data) {
    final tourId = _resolveTourId(data);
    if (tourId == null) return null;
    final child = data.child;
    final studentId = child?.rosterStudentId?.trim();
    final studentName = child?.name.trim();
    return Uri(
      path: '/media/timeline',
      queryParameters: {
        'tourId': tourId,
        if (studentId != null && studentId.isNotEmpty) 'studentId': studentId,
        if (studentName != null && studentName.isNotEmpty)
          'studentName': studentName,
      },
    );
  }

  Future<void> _logout(BuildContext context, WidgetRef ref) async {
    final success = await ref.read(authViewModelProvider.notifier).logout();
    if (context.mounted && success) {
      context.go('/login');
      return;
    }
    if (context.mounted) {
      final message = ref.read(authViewModelProvider).errorMessage;
      _showMessage(context, message ?? 'Không thể đăng xuất.');
    }
  }

  void _showMessage(BuildContext context, String message) {
    ScaffoldMessenger.of(context)
      ..hideCurrentSnackBar()
      ..showSnackBar(SnackBar(content: Text(message)));
  }

  bool _allowsMobileParentMediaUpload(ParentDashboardData data) => true;

  Future<String> _mobileActorRole(WidgetRef ref) async {
    final role = await ref.read(routeGuardsProvider).userRole;
    return role == 'TEACHER' ? 'TEACHER' : 'PARENT';
  }

  Future<String> _mobileActorLabel(WidgetRef ref) async {
    final role = await _mobileActorRole(ref);
    return role == 'TEACHER' ? 'Giáo viên' : 'Phụ huynh';
  }

  void _openMediaTimeline(BuildContext context, ParentDashboardData data) {
    final uri = _mediaTimelineUri(data);
    if (uri == null) {
      _showMessage(context, 'Chưa có tour đang hoạt động để mở media.');
      return;
    }
    context.push(uri.toString());
  }

  Future<void> _openIncidentReport(
    BuildContext context,
    WidgetRef ref,
    ParentDashboardData data,
  ) async {
    final tourId = _resolveTourId(data);
    if (tourId == null) {
      _showMessage(
        context,
        'Chua xac dinh duoc tour dang hoat dong de bao cao su co.',
      );
      return;
    }
    final reporterRole = await _mobileActorRole(ref);
    if (!context.mounted) return;
    final uri = Uri(
      path: '/incident/create',
      queryParameters: {
        'tourId': tourId,
        'reporterRole': reporterRole,
        if (data.child?.rosterStudentId?.isNotEmpty == true)
          'studentId': data.child!.rosterStudentId!,
      },
    );
    context.push(uri.toString());
  }

  Future<void> _openNewsfeed(
    BuildContext context,
    WidgetRef ref,
    ParentDashboardData data,
  ) async {
    final tourId = _resolveTourId(data);
    final actorLabel = await _mobileActorLabel(ref);
    if (!context.mounted) return;
    final queryParameters = <String, String>{'title': 'Newsfeed $actorLabel'};
    queryParameters['actor'] = actorLabel;
    if (tourId != null) {
      queryParameters['tourId'] = tourId;
    }
    final child = data.child;
    final studentId = child?.rosterStudentId?.trim();
    final studentName = child?.name.trim();
    if (studentId != null && studentId.isNotEmpty) {
      queryParameters['studentId'] = studentId;
    }
    if (studentName != null && studentName.isNotEmpty) {
      queryParameters['studentName'] = studentName;
    }
    final uri = Uri(path: '/newsfeed', queryParameters: queryParameters);
    context.push(uri.toString());
  }

  void _openFaceEnroll(BuildContext context, ParentDashboardData data) {
    final child = data.child;
    if (child == null) {
      _showMessage(
        context,
        'Vui lòng liên kết học sinh trước khi đăng ký khuôn mặt.',
      );
      return;
    }
    final studentId = child.rosterStudentId;
    if (studentId == null || studentId.isEmpty) {
      _showMessage(
        context,
        'Chưa có mã học sinh từ hệ thống. Vui lòng liên kết lại.',
      );
      return;
    }
    final operationPlanId = child.operationPlanId ?? data.trip?.tourId;
    if (operationPlanId == null || operationPlanId.isEmpty) {
      _showMessage(
        context,
        'Chua xac dinh duoc tour cua hoc sinh. Vui long lien ket lai chuyen di.',
      );
      return;
    }
    Navigator.of(context).push<bool>(
      MaterialPageRoute(
        builder: (_) => ParentFaceEnrollPage(
          studentId: studentId,
          // schoolId omitted – backend resolves from rosterStudentId
          schoolId: '',
          operationPlanId: operationPlanId,
          studentName: child.name,
        ),
      ),
    );
  }

  void _selectNavigation(
    BuildContext context,
    WidgetRef ref,
    ParentDashboardData data,
    int index,
  ) {
    switch (index) {
      case 1:
        _showChildProfile(context, ref, data);
      case 2:
        _showTripInfo(context, ref, data);
      case 3:
        _showLivestream(context, ref, data);
      case 4:
        context.push('/profile');
    }
  }

  void _openQuickAction(
    BuildContext context,
    WidgetRef ref,
    ParentDashboardData data,
    ParentQuickAction action,
  ) {
    switch (action.kind) {
      case ParentQuickActionKind.linkChild:
        _showLinkChild(context, ref, data);
      case ParentQuickActionKind.childProfile:
        _showChildProfile(context, ref, data);
      case ParentQuickActionKind.documents:
        _showDocuments(context, data);
      case ParentQuickActionKind.authorizations:
        _showAuthorizations(context, ref, data);
      case ParentQuickActionKind.tripInfo:
        _showTripInfo(context, ref, data);
      case ParentQuickActionKind.incidents:
        _showIncidents(context, ref, data);
      case ParentQuickActionKind.mediaUpload:
        _showMediaUpload(context, data);
      case ParentQuickActionKind.livestream:
        _showLivestream(context, ref, data);
      case ParentQuickActionKind.postTourHistory:
        _showPostTourHistory(context, data);
      case ParentQuickActionKind.media:
        _openMediaTimeline(context, data);
      case ParentQuickActionKind.newsfeed:
        _openNewsfeed(context, ref, data);
      case ParentQuickActionKind.trackingMap:
        context.go('/tracking');
      case ParentQuickActionKind.aiAssistant:
        context.push('/ai-assistant');
      case ParentQuickActionKind.faceEnroll:
        _openFaceEnroll(context, data);
    }
  }

  Future<void> _showPanel(
    BuildContext context, {
    required String title,
    required Widget child,
  }) {
    return showModalBottomSheet<void>(
      context: context,
      showDragHandle: true,
      isScrollControlled: true,
      backgroundColor: AppTheme.surfaceLowest,
      builder: (context) => SafeArea(
        child: DraggableScrollableSheet(
          expand: false,
          initialChildSize: 0.86,
          maxChildSize: 0.94,
          minChildSize: 0.45,
          builder: (context, controller) => ListView(
            controller: controller,
            padding: const EdgeInsets.fromLTRB(16, 0, 16, 28),
            children: [
              Row(
                children: [
                  Expanded(
                    child: Text(
                      title,
                      style: Theme.of(context).textTheme.titleLarge?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ),
                  IconButton(
                    tooltip: 'Đóng',
                    onPressed: () => Navigator.of(context).pop(),
                    icon: const Icon(Icons.close_rounded),
                  ),
                ],
              ),
              const SizedBox(height: 12),
              child,
            ],
          ),
        ),
      ),
    );
  }

  Future<void> _showLinkChild(
    BuildContext context,
    WidgetRef ref,
    ParentDashboardData data,
  ) {
    return _showPanel(
      context,
      title: 'Liên kết học sinh',
      child: ParentLinkChildFlow(
        linkedChild: data.child,
        onLinked: () {
          Navigator.of(context).pop();
          ref
              .read(parentDashboardViewModelProvider.notifier)
              .load(selectedRosterStudentId: data.child?.rosterStudentId);
          _showMessage(context, 'Liên kết học sinh thành công.');
        },
      ),
    );
  }

  Future<void> _showChildProfile(
    BuildContext context,
    WidgetRef ref,
    ParentDashboardData data,
  ) {
    final child = data.child;
    return _showPanel(
      context,
      title: 'Hồ sơ học sinh',
      child: child == null
          ? _EmptyPanel(
              icon: Icons.child_care_outlined,
              title: 'Chưa liên kết học sinh',
              description:
                  'Hãy liên kết bằng mã định danh học sinh hoặc họ tên kèm ngày sinh đúng roster, sau đó xác thực OTP.',
              actionLabel: 'Liên kết ngay',
              onPressed: () {
                Navigator.of(context).pop();
                _showLinkChild(context, ref, data);
              },
            )
          : Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                _StudentHeader(child: child),
                const SizedBox(height: 12),
                _InfoCard(
                  children: [
                    _InfoRow(label: 'Trường', value: child.schoolName),
                    _InfoRow(label: 'Lớp', value: child.className),
                    _InfoRow(label: 'Mã học sinh', value: child.studentCode),
                    _InfoRow(label: 'Ngày sinh', value: child.dateOfBirth),
                    _InfoRow(label: 'Trạng thái', value: child.statusLabel),
                    _InfoRow(label: 'Liên kết', value: child.linkedAtLabel),
                  ],
                ),
                const SizedBox(height: 12),
                OutlinedButton.icon(
                  onPressed: () {
                    Navigator.of(context).pop();
                    _openMediaTimeline(context, data);
                  },
                  icon: const Icon(Icons.photo_library_outlined),
                  label: const Text('Xem media của con'),
                ),
                const SizedBox(height: 12),
                _InfoCard(
                  title: 'Ghi chú y tế được phép xem',
                  children: [
                    Text(
                      child.medicalNote,
                      style: Theme.of(
                        context,
                      ).textTheme.bodyMedium?.copyWith(height: 1.45),
                    ),
                  ],
                ),
              ],
            ),
    );
  }

  Future<void> _showDocuments(BuildContext context, ParentDashboardData data) {
    return _showPanel(
      context,
      title: 'Giấy tờ tham gia',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          _PolicyBanner(
            icon: Icons.assignment_turned_in_outlined,
            text:
                'Phụ huynh chỉ xem trạng thái giấy tờ do nhà trường quản lý. Ghi chú phúc lợi chỉ được gửi khi nhà trường mở quyền.',
          ),
          const SizedBox(height: 12),
          for (final document in data.documents) ...[
            _DocumentTile(document: document),
            const SizedBox(height: 10),
          ],
          if (data.schoolAllowsWelfareNote)
            FilledButton.icon(
              onPressed: () => _showMessage(
                context,
                'Ghi chú phúc lợi đã được lưu ở trạng thái chờ nhà trường rà soát.',
              ),
              icon: const Icon(Icons.note_add_outlined),
              label: const Text('Gửi ghi chú phúc lợi'),
            )
          else
            const _PolicyBanner(
              icon: Icons.lock_outline,
              text: 'Nhà trường chưa mở quyền nhập ghi chú bổ sung.',
            ),
        ],
      ),
    );
  }

  Future<void> _showAuthorizations(
    BuildContext context,
    WidgetRef ref,
    ParentDashboardData data,
  ) {
    return _showPanel(
      context,
      title: 'Trạng thái uy quyen',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          const _PolicyBanner(
            icon: Icons.privacy_tip_outlined,
            text:
                'Bạn có thể quản lý từng mục đích xử lý dữ liệu cho chuyến đi đang hoạt động.',
          ),
          const SizedBox(height: 12),
          if (data.child?.rosterStudentId?.isNotEmpty == true &&
              data.child?.operationPlanId?.isNotEmpty == true)
            FilledButton.icon(
              onPressed: () async {
                Navigator.of(context).pop();
                final saved = await Navigator.of(context).push<bool>(
                  MaterialPageRoute(
                    builder: (_) => TripConsentPage(
                      rosterStudentId: data.child!.rosterStudentId!,
                      operationPlanId: data.child!.operationPlanId!,
                      studentName: data.child!.name,
                    ),
                  ),
                );
                if (saved == true) {
                  ref
                      .read(parentDashboardViewModelProvider.notifier)
                      .load(
                        selectedRosterStudentId: data.child!.rosterStudentId,
                      );
                }
              },
              icon: const Icon(Icons.fact_check_outlined),
              label: const Text('Xem và xác nhận đồng thuận'),
            ),
          const SizedBox(height: 12),
          if (data.authorizations.isEmpty)
            const _EmptyPanel(
              icon: Icons.verified_user_outlined,
              title: 'Chưa có dữ liệu ủy quyền',
              description:
                  'Thông tin ủy quyền sẽ hiển thị khi nhà trường xác nhận hồ sơ.',
            )
          else
            for (final item in data.authorizations) ...[
              _AuthorizationTile(item: item),
              const SizedBox(height: 10),
            ],
        ],
      ),
    );
  }

  Future<void> _showTripInfo(
    BuildContext context,
    WidgetRef ref,
    ParentDashboardData data,
  ) {
    final trip = data.trip;
    return _showPanel(
      context,
      title: 'Thông tin chuyến đi',
      child: trip == null
          ? const _EmptyPanel(
              icon: Icons.route_outlined,
              title: 'Chưa có chuyến đi',
              description:
                  'Thông tin tour sẽ hiển thị khi nhà trường gán học sinh vào tour.',
            )
          : Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                _InfoCard(
                  title: trip.tourName,
                  children: [
                    _InfoRow(label: 'Ngày tour', value: trip.tourDate),
                    _InfoRow(label: 'Phương tiện', value: trip.vehicleLabel),
                    _InfoRow(
                      label: 'Checkpoint hiện tại',
                      value: trip.currentCheckpoint,
                    ),
                    _InfoRow(
                      label: 'Checkpoint tiếp theo',
                      value: trip.nextCheckpoint,
                    ),
                    _InfoRow(
                      label: 'Điểm danh',
                      value: '${trip.attendanceLabel} - ${trip.attendanceTime}',
                    ),
                  ],
                ),
                const SizedBox(height: 12),
                _InfoCard(
                  title: 'Vị trí được phép hiển thị',
                  children: [
                    Row(
                      children: [
                        Container(
                          width: 72,
                          height: 72,
                          decoration: BoxDecoration(
                            color: AppTheme.secondaryContainer,
                            borderRadius: BorderRadius.circular(8),
                          ),
                          child: const Icon(
                            Icons.map_outlined,
                            color: AppTheme.secondary,
                            size: 34,
                          ),
                        ),
                        const SizedBox(width: 12),
                        Expanded(child: Text(trip.locationSummary)),
                      ],
                    ),
                  ],
                ),
                const SizedBox(height: 12),
                _InfoCard(
                  title: 'Lịch trình',
                  children: [
                    for (final item in trip.schedule) _ScheduleRow(item: item),
                  ],
                ),
                const SizedBox(height: 12),
                _InfoCard(
                  title: 'Media va livestream',
                  children: [
                    _InfoRow(
                      label: 'Media đã duyệt',
                      value: '${trip.approvedMediaCount} ảnh/video',
                    ),
                    _InfoRow(
                      label: 'Livestream',
                      value: trip.livestreamActive
                          ? 'Đang có phiên live'
                          : 'Không có phiên live',
                    ),
                    if (trip.livestreamActive)
                      FilledButton.icon(
                        onPressed: () => _openParentLivestream(
                          context,
                          ref,
                          tourIdFilter: trip.tourId,
                        ),
                        icon: const Icon(Icons.play_circle_outline),
                        label: const Text('Mở livestream'),
                      ),
                  ],
                ),
                const SizedBox(height: 12),
                _InfoCard(
                  title: 'Liên hệ tour',
                  children: [
                    for (final contact in trip.contacts)
                      Padding(
                        padding: const EdgeInsets.only(bottom: 6),
                        child: Text(contact),
                      ),
                  ],
                ),
              ],
            ),
    );
  }

  Future<void> _showIncidents(
    BuildContext context,
    WidgetRef ref,
    ParentDashboardData data,
  ) {
    return _showPanel(
      context,
      title: 'Sự cố liên quan đến con',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          FilledButton.icon(
            onPressed: () {
              Navigator.of(context).pop();
              _openIncidentReport(context, ref, data);
            },
            icon: const Icon(Icons.report_problem_outlined),
            label: const Text('Bao cao su co'),
          ),
          const SizedBox(height: 12),
          if (data.incidents.isEmpty)
            const _EmptyPanel(
              icon: Icons.verified_outlined,
              title: 'Không có sự cố',
              description:
                  'Nếu có sự cố được phép hiển thị, thông tin sẽ xuất hiện tại đây.',
            )
          else
            for (final incident in data.incidents) ...[
              _IncidentTile(incident: incident),
              const SizedBox(height: 10),
            ],
        ],
      ),
    );
  }

  Future<void> _showMediaUpload(
    BuildContext context,
    ParentDashboardData data,
  ) {
    final mediaAllowed = _allowsMobileParentMediaUpload(data);
    return _showPanel(
      context,
      title: 'Gửi media tour',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          if (!mediaAllowed)
            const _PolicyBanner(
              icon: Icons.block_outlined,
              text:
                  'Chỉ phụ huynh đi cùng và có ủy quyền media mới được gửi ảnh/video.',
            )
          else ...[
            const _PolicyBanner(
              icon: Icons.photo_camera_outlined,
              text:
                  'Media gửi lên sẽ ở trạng thái chờ duyệt trước khi hiển thị cho phụ huynh khác.',
            ),
            const SizedBox(height: 12),
            OutlinedButton.icon(
              onPressed: () {
                final uri = _mediaTimelineUri(data);
                if (uri == null) {
                  _showMessage(
                    context,
                    'Chưa có tour đang hoạt động để gửi media.',
                  );
                  return;
                }
                Navigator.of(context).pop();
                context.push(uri.toString());
              },
              icon: const Icon(Icons.upload_file_outlined),
              label: const Text('Chọn ảnh/video'),
            ),
          ],
          const SizedBox(height: 16),
          if (data.mediaSubmissions.isNotEmpty) ...[
            _SectionTitle(title: 'Lần gửi gần đây'),
            const SizedBox(height: 8),
            for (final submission in data.mediaSubmissions) ...[
              _MediaSubmissionTile(submission: submission),
              const SizedBox(height: 8),
            ],
          ],
        ],
      ),
    );
  }

  Future<void> _openParentLivestream(
    BuildContext context,
    WidgetRef ref, {
    String? tourIdFilter,
  }) async {
    try {
      final sessions = await ref
          .read(livestreamRepositoryProvider)
          .getParentActiveLivestreams();
      if (!context.mounted) return;
      final selected = await showParentLivestreamPicker(
        context,
        sessions,
        tourIdFilter: tourIdFilter,
      );
      if (selected == null || !context.mounted) return;
      final actorRole = await _mobileActorRole(ref);
      final actorLabel = await _mobileActorLabel(ref);
      if (!context.mounted) return;
      context.push(
        '/livestream/watch',
        extra: {
          'tourId': selected.tourId,
          'sessionId': selected.sessionId,
          'title': selected.title ?? selected.tourName,
          'viewerRole': actorRole,
          'viewerName': actorLabel,
        },
      );
    } catch (e) {
      if (context.mounted) {
        _showMessage(context, 'Không thể tải danh sách livestream: $e');
      }
    }
  }

  Future<void> _showLivestream(
    BuildContext context,
    WidgetRef ref,
    ParentDashboardData data,
  ) {
    final liveAllowed = data.authorizations.any(
      (item) =>
          item.kind == ParentAuthorizationKind.livestream &&
          item.status == ParentAuthorizationStatus.authorized,
    );
    final canStart =
        data.isAccompanyingParent &&
        liveAllowed &&
        (data.trip?.livestreamActive ?? false);
    return _showPanel(
      context,
      title: 'Livestream phụ huynh đi cùng',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          _PolicyBanner(
            icon: canStart ? Icons.videocam_outlined : Icons.lock_outline,
            text: canStart
                ? 'Bạn được gán là phụ huynh đi cùng. Hệ thống sẽ tạo phiên live sau khi xác nhận lịch và chính sách.'
                : 'Không đủ điều kiện bắt đầu livestream: cần phụ huynh đi cùng, tour đang live và ủy quyền livestream.',
          ),
          const SizedBox(height: 12),
          FilledButton.icon(
            onPressed: canStart
                ? () => _showMessage(
                    context,
                    'Phiên livestream đã được khởi tạo ở trạng thái đang hoạt động.',
                  )
                : null,
            icon: const Icon(Icons.videocam_outlined),
            label: const Text('Bắt đầu livestream'),
          ),
          const SizedBox(height: 12),
          OutlinedButton.icon(
            onPressed: liveAllowed
                ? () {
                    Navigator.pop(context);
                    _openParentLivestream(
                      context,
                      ref,
                      tourIdFilter: _resolveTourId(data),
                    );
                  }
                : null,
            icon: const Icon(Icons.play_arrow_rounded),
            label: const Text('Xem livestream'),
          ),
          const SizedBox(height: 12),
          OutlinedButton.icon(
            onPressed: liveAllowed && _resolveTourId(data) != null
                ? () {
                    Navigator.pop(context);
                    context.push(
                      '/livestream/replay',
                      extra: {
                        'tourId': _resolveTourId(data),
                        'title': data.trip?.tourName ?? 'Livestream',
                      },
                    );
                  }
                : null,
            icon: const Icon(Icons.replay_rounded),
            label: const Text('Xem lại livestream (VOD)'),
          ),
        ],
      ),
    );
  }

  Future<void> _showPostTourHistory(
    BuildContext context,
    ParentDashboardData data,
  ) {
    return _showPanel(
      context,
      title: 'Lịch sử sau tour',
      child: data.postTourHistory.isEmpty
          ? const _EmptyPanel(
              icon: Icons.history_outlined,
              title: 'Chưa có lịch sử',
              description:
                  'Lịch sử tour đã đóng sẽ hiển thị trong thời hạn lưu trữ.',
            )
          : Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                const _PolicyBanner(
                  icon: Icons.timer_outlined,
                  text:
                      'Sau khi tour đóng, dữ liệu realtime và livestream live không khả dụng; chỉ còn lịch sử trong thời hạn lưu trữ.',
                ),
                const SizedBox(height: 12),
                for (final history in data.postTourHistory) ...[
                  _HistoryTile(history: history),
                  const SizedBox(height: 10),
                ],
              ],
            ),
    );
  }

  Future<void> _showAlerts(BuildContext context, ParentDashboardData data) {
    return _showPanel(
      context,
      title: 'Thông báo',
      child: Column(
        children: [
          for (final alert in data.recentAlerts) ...[
            _AlertCard(alert: alert),
            const SizedBox(height: 8),
          ],
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final viewState = ref.watch(parentDashboardViewModelProvider);
    final data = viewState.data;
    if (data != null) {
      return _buildDashboard(context, ref, data);
    }
    if (viewState.isLoading) {
      return const Scaffold(
        backgroundColor: AppTheme.surfaceLight,
        body: Center(child: CircularProgressIndicator()),
      );
    }
    return Scaffold(
      backgroundColor: AppTheme.surfaceLight,
      body: Center(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              const Icon(
                Icons.cloud_off_outlined,
                size: 48,
                color: AppTheme.onSurfaceVariant,
              ),
              const SizedBox(height: 12),
              Text(
                viewState.errorMessage ?? 'Không thể tải bảng điều khiển.',
                textAlign: TextAlign.center,
              ),
              const SizedBox(height: 12),
              OutlinedButton(
                onPressed: () =>
                    ref.read(parentDashboardViewModelProvider.notifier).load(),
                child: const Text('Thử lại'),
              ),
            ],
          ),
        ),
      ),
    );
  }

  Widget _buildDashboard(
    BuildContext context,
    WidgetRef ref,
    ParentDashboardData data,
  ) {
    return Scaffold(
      backgroundColor: AppTheme.surfaceLight,
      drawer: _ParentDrawer(
        onHome: () => Navigator.of(context).pop(),
        onOpen: (kind) {
          Navigator.of(context).pop();
          _openQuickAction(
            context,
            ref,
            data,
            ParentQuickAction(kind: kind, label: ''),
          );
        },
        onLogout: () => _logout(context, ref),
      ),
      appBar: AppBar(
        toolbarHeight: 64,
        centerTitle: true,
        elevation: 1,
        shadowColor: Colors.black.withValues(alpha: 0.12),
        backgroundColor: AppTheme.surface,
        leading: Builder(
          builder: (context) => IconButton(
            tooltip: 'Mở trình đơn',
            onPressed: () => Scaffold.of(context).openDrawer(),
            icon: const Icon(Icons.menu_rounded),
            color: AppTheme.secondary,
          ),
        ),
        title: const Text(
          'VENTOURKIDS',
          style: TextStyle(
            color: AppTheme.secondary,
            fontSize: 20,
            fontWeight: FontWeight.w800,
          ),
        ),
        actions: [
          Padding(
            padding: const EdgeInsets.only(right: 4),
            child: IconButton(
              tooltip: 'Xem thông báo',
              onPressed: () => _showAlerts(context, data),
              icon: _NotificationIcon(count: data.notificationCount),
              color: AppTheme.secondary,
            ),
          ),
        ],
      ),
      body: Align(
        alignment: Alignment.topCenter,
        child: ConstrainedBox(
          constraints: const BoxConstraints(maxWidth: 896),
          child: ListView(
            key: const Key('parent-dashboard-scroll'),
            padding: const EdgeInsets.fromLTRB(16, 24, 16, 32),
            children: [
              _DashboardHeader(updatedLabel: data.updatedLabel),
              const SizedBox(height: 18),
              if (data.trip == null)
                const _NoActiveTourCard()
              else
                _JourneyCard(
                  journey: data.currentJourney,
                  onTap: () => _showTripInfo(context, ref, data),
                ),
              const SizedBox(height: 20),
              _QuickAccessSection(
                actions: _withNewsfeedAction(data.quickActions),
                onPressed: (action) =>
                    _openQuickAction(context, ref, data, action),
              ),
              const SizedBox(height: 20),
              _ChildProfileSummary(
                child: data.child,
                children: data.children,
                onSelectChild: (rosterStudentId) => ref
                    .read(parentDashboardViewModelProvider.notifier)
                    .selectChild(rosterStudentId),
                onTap: () => _showChildProfile(context, ref, data),
                onLink: () => _showLinkChild(context, ref, data),
                onViewMedia: () => _openMediaTimeline(context, data),
              ),
              if (data.authorizations.isNotEmpty) ...[
                const SizedBox(height: 20),
                _AuthorizationPreview(
                  items: data.authorizations,
                  onTap: () => _showAuthorizations(context, ref, data),
                ),
              ],
              if (data.recentAlerts.isNotEmpty) ...[
                const SizedBox(height: 20),
                _RecentAlertsSection(
                  alerts: data.recentAlerts,
                  onViewAll: () => _showAlerts(context, data),
                ),
              ],
            ],
          ),
        ),
      ),
      bottomNavigationBar: NavigationBar(
        height: 72,
        selectedIndex: 0,
        backgroundColor: AppTheme.surfaceContainer,
        indicatorColor: AppTheme.secondaryContainer,
        labelBehavior: NavigationDestinationLabelBehavior.alwaysShow,
        onDestinationSelected: (index) =>
            _selectNavigation(context, ref, data, index),
        destinations: const [
          NavigationDestination(
            selectedIcon: Icon(Icons.home_rounded),
            icon: Icon(Icons.home_outlined),
            label: 'Trang chủ',
          ),
          NavigationDestination(
            selectedIcon: Icon(Icons.child_care_rounded),
            icon: Icon(Icons.child_care_outlined),
            label: 'Con',
          ),
          NavigationDestination(
            selectedIcon: Icon(Icons.route_rounded),
            icon: Icon(Icons.route_outlined),
            label: 'Chuyến',
          ),
          NavigationDestination(
            selectedIcon: Icon(Icons.play_circle_filled_rounded),
            icon: Icon(Icons.play_circle_outline_rounded),
            label: 'Video', // Tab xem VOD / Livestream
          ),
          NavigationDestination(
            selectedIcon: Icon(Icons.person_rounded),
            icon: Icon(Icons.person_outline_rounded),
            label: 'Hồ sơ',
          ),
        ],
      ),
    );
  }
}

class _DashboardHeader extends StatelessWidget {
  const _DashboardHeader({required this.updatedLabel});

  final String updatedLabel;

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          'Bảng điều khiển phụ huynh',
          style: Theme.of(context).textTheme.headlineMedium?.copyWith(
            color: AppTheme.onSurface,
            fontWeight: FontWeight.w800,
          ),
        ),
        const SizedBox(height: 4),
        Row(
          children: [
            const Icon(
              Icons.sync_rounded,
              size: 16,
              color: AppTheme.onSurfaceVariant,
            ),
            const SizedBox(width: 4),
            Text(
              updatedLabel,
              style: Theme.of(
                context,
              ).textTheme.bodySmall?.copyWith(color: AppTheme.onSurfaceVariant),
            ),
          ],
        ),
      ],
    );
  }
}

class _NoActiveTourCard extends StatelessWidget {
  const _NoActiveTourCard();

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    return _DashboardCard(
      emphasized: true,
      child: Padding(
        padding: const EdgeInsets.all(18),
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Container(
              width: 44,
              height: 44,
              decoration: BoxDecoration(
                color: AppTheme.secondaryContainer.withValues(alpha: 0.7),
                borderRadius: BorderRadius.circular(8),
              ),
              child: const Icon(
                Icons.route_outlined,
                color: AppTheme.secondary,
              ),
            ),
            const SizedBox(width: 14),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    'Không có tour nào đang diễn ra',
                    style: textTheme.titleMedium?.copyWith(
                      color: AppTheme.onSurface,
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                  const SizedBox(height: 4),
                  Text(
                    'Tour hiện tại sẽ tự động hiển thị khi hệ thống có dữ liệu đang hoạt động.',
                    style: textTheme.bodyMedium?.copyWith(
                      color: AppTheme.onSurfaceVariant,
                      height: 1.35,
                    ),
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _JourneyCard extends StatelessWidget {
  const _JourneyCard({required this.journey, required this.onTap});

  final ParentJourneySummary journey;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    return _DashboardCard(
      emphasized: true,
      child: InkWell(
        borderRadius: BorderRadius.circular(8),
        onTap: onTap,
        child: Padding(
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          'HÀNH TRÌNH ĐANG DIỄN RA',
                          style: textTheme.labelSmall?.copyWith(
                            color: AppTheme.onSurfaceVariant,
                            fontWeight: FontWeight.w800,
                            letterSpacing: 1,
                          ),
                        ),
                        const SizedBox(height: 4),
                        Text(
                          journey.name,
                          style: textTheme.titleLarge?.copyWith(
                            color: AppTheme.onSurface,
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(width: 8),
                  _StatusChip(
                    label: journey.statusLabel,
                    color: AppTheme.accentGreen,
                    icon: Icons.radio_button_checked,
                  ),
                ],
              ),
              const SizedBox(height: 16),
              Container(
                padding: const EdgeInsets.all(16),
                decoration: BoxDecoration(
                  color: AppTheme.surfaceLow,
                  borderRadius: BorderRadius.circular(8),
                ),
                child: Column(
                  children: [
                    Row(
                      children: [
                        Expanded(
                          child: _Metric(
                            label: 'Còn lại',
                            value: journey.remainingDistance,
                          ),
                        ),
                        const SizedBox(width: 16),
                        Expanded(
                          child: _Metric(
                            label: 'ETA',
                            value: journey.estimatedArrival,
                            alignment: CrossAxisAlignment.end,
                            textAlign: TextAlign.end,
                          ),
                        ),
                      ],
                    ),
                    const Padding(
                      padding: EdgeInsets.symmetric(vertical: 12),
                      child: Divider(height: 1, color: AppTheme.surfaceVariant),
                    ),
                    Row(
                      children: [
                        const Icon(
                          Icons.check_circle_rounded,
                          size: 22,
                          color: AppTheme.accentGreen,
                        ),
                        const SizedBox(width: 8),
                        Expanded(
                          child: Text(
                            journey.punctualityLabel,
                            style: textTheme.bodyMedium?.copyWith(
                              color: AppTheme.onSurface,
                              fontWeight: FontWeight.w600,
                            ),
                          ),
                        ),
                        const Icon(Icons.chevron_right_rounded),
                      ],
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _QuickAccessSection extends StatelessWidget {
  const _QuickAccessSection({required this.actions, required this.onPressed});

  final List<ParentQuickAction> actions;
  final ValueChanged<ParentQuickAction> onPressed;

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        const _SectionTitle(title: 'Truy cập nhanh'),
        const SizedBox(height: 12),
        GridView.builder(
          shrinkWrap: true,
          physics: const NeverScrollableScrollPhysics(),
          itemCount: actions.length,
          gridDelegate: const SliverGridDelegateWithFixedCrossAxisCount(
            crossAxisCount: 3,
            mainAxisSpacing: 8,
            crossAxisSpacing: 8,
            childAspectRatio: 0.98,
          ),
          itemBuilder: (context, index) => _QuickAccessButton(
            action: actions[index],
            onPressed: () => onPressed(actions[index]),
          ),
        ),
      ],
    );
  }
}

List<ParentQuickAction> _withNewsfeedAction(List<ParentQuickAction> actions) {
  final hasNewsfeed = actions.any(
    (action) => action.kind == ParentQuickActionKind.newsfeed,
  );
  if (hasNewsfeed) return actions;
  return [
    const ParentQuickAction(
      kind: ParentQuickActionKind.newsfeed,
      label: 'Newsfeed',
    ),
    ...actions,
  ];
}

class _QuickAccessButton extends StatelessWidget {
  const _QuickAccessButton({required this.action, required this.onPressed});

  final ParentQuickAction action;
  final VoidCallback onPressed;

  IconData get _icon => switch (action.kind) {
    ParentQuickActionKind.linkChild => Icons.add_link_outlined,
    ParentQuickActionKind.childProfile => Icons.child_care_outlined,
    ParentQuickActionKind.documents => Icons.assignment_outlined,
    ParentQuickActionKind.authorizations => Icons.verified_user_outlined,
    ParentQuickActionKind.tripInfo => Icons.route_outlined,
    ParentQuickActionKind.incidents => Icons.health_and_safety_outlined,
    ParentQuickActionKind.mediaUpload => Icons.upload_file_outlined,
    ParentQuickActionKind.livestream => Icons.videocam_outlined,
    ParentQuickActionKind.postTourHistory => Icons.history_outlined,
    ParentQuickActionKind.media => Icons.photo_library_outlined,
    ParentQuickActionKind.newsfeed => Icons.dynamic_feed_outlined,
    ParentQuickActionKind.trackingMap => Icons.map_outlined,
    ParentQuickActionKind.aiAssistant => Icons.smart_toy_outlined,
    ParentQuickActionKind.faceEnroll => Icons.face_retouching_natural_rounded,
  };

  @override
  Widget build(BuildContext context) {
    return Material(
      color: AppTheme.surfaceLowest,
      borderRadius: BorderRadius.circular(8),
      child: InkWell(
        onTap: onPressed,
        borderRadius: BorderRadius.circular(8),
        child: Container(
          padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 10),
          decoration: BoxDecoration(
            borderRadius: BorderRadius.circular(8),
            border: Border.all(color: AppTheme.outlineVariant),
          ),
          child: Column(
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              Icon(_icon, color: AppTheme.secondary, size: 28),
              const SizedBox(height: 8),
              Text(
                action.label,
                maxLines: 2,
                overflow: TextOverflow.ellipsis,
                textAlign: TextAlign.center,
                style: Theme.of(context).textTheme.labelMedium?.copyWith(
                  color: AppTheme.onSurface,
                  fontWeight: FontWeight.w700,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _ChildProfileSummary extends StatelessWidget {
  const _ChildProfileSummary({
    required this.child,
    required this.children,
    required this.onSelectChild,
    required this.onTap,
    required this.onLink,
    required this.onViewMedia,
  });

  final ParentChildSummary? child;
  final List<ParentChildSummary> children;
  final ValueChanged<String> onSelectChild;
  final VoidCallback onTap;
  final VoidCallback onLink;
  final VoidCallback onViewMedia;

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        _SectionTitle(
          title: children.length > 1
              ? 'Học sinh đã liên kết (${children.length})'
              : 'Hồ sơ của con',
        ),
        if (children.length > 1) ...[
          const SizedBox(height: 12),
          SizedBox(
            height: 44,
            child: ListView.separated(
              scrollDirection: Axis.horizontal,
              itemCount: children.length,
              separatorBuilder: (context, index) => const SizedBox(width: 8),
              itemBuilder: (context, index) {
                final item = children[index];
                final selected = child?.rosterStudentId == item.rosterStudentId;
                return ChoiceChip(
                  label: Text(item.name),
                  selected: selected,
                  onSelected: (_) {
                    final rosterStudentId = item.rosterStudentId;
                    if (rosterStudentId != null && rosterStudentId.isNotEmpty) {
                      onSelectChild(rosterStudentId);
                    }
                  },
                );
              },
            ),
          ),
        ],
        const SizedBox(height: 12),
        _DashboardCard(
          primaryBorder: true,
          child: child == null
              ? Padding(
                  padding: const EdgeInsets.all(18),
                  child: Column(
                    children: [
                      const _ChildAvatar(),
                      const SizedBox(height: 12),
                      const Text(
                        'Chưa có học sinh nào',
                        textAlign: TextAlign.center,
                      ),
                      const SizedBox(height: 6),
                      Text(
                        'Liên kết hồ sơ học sinh để xem tour, điểm danh và thông báo liên quan.',
                        textAlign: TextAlign.center,
                        style: Theme.of(context).textTheme.bodySmall?.copyWith(
                          color: AppTheme.onSurfaceVariant,
                          height: 1.35,
                        ),
                      ),
                      const SizedBox(height: 12),
                      FilledButton.icon(
                        onPressed: onLink,
                        icon: const Icon(Icons.add_link_outlined),
                        label: const Text('Liên kết ngay'),
                      ),
                    ],
                  ),
                )
              : Padding(
                  padding: const EdgeInsets.fromLTRB(0, 4, 0, 12),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      Material(
                        color: Colors.transparent,
                        child: ListTile(
                          onTap: onTap,
                          leading: const _ChildAvatar(),
                          title: Text(
                            child!.name,
                            style: const TextStyle(fontWeight: FontWeight.w800),
                          ),
                          subtitle: Text(
                            '${child!.className} - ${child!.schoolName}',
                          ),
                          trailing: const Icon(Icons.chevron_right_rounded),
                        ),
                      ),
                      Padding(
                        padding: const EdgeInsets.symmetric(horizontal: 16),
                        child: OutlinedButton.icon(
                          onPressed: onViewMedia,
                          icon: const Icon(Icons.photo_library_outlined),
                          label: const Text('Xem media của con'),
                        ),
                      ),
                    ],
                  ),
                ),
        ),
      ],
    );
  }
}

class _AuthorizationPreview extends StatelessWidget {
  const _AuthorizationPreview({required this.items, required this.onTap});

  final List<ParentAuthorizationSummary> items;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Row(
          children: [
            const Expanded(child: _SectionTitle(title: 'Ủy quyền và truy cập')),
            TextButton(onPressed: onTap, child: const Text('Chi tiết')),
          ],
        ),
        const SizedBox(height: 8),
        _DashboardCard(
          child: Padding(
            padding: const EdgeInsets.all(12),
            child: Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                for (final item in items)
                  _StatusChip(
                    label: item.statusLabel,
                    color: _authorizationColor(item.status),
                    icon: _authorizationIcon(item.kind),
                  ),
              ],
            ),
          ),
        ),
      ],
    );
  }
}

class _RecentAlertsSection extends StatelessWidget {
  const _RecentAlertsSection({required this.alerts, required this.onViewAll});

  final List<ParentAlert> alerts;
  final VoidCallback onViewAll;

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Row(
          children: [
            const Expanded(child: _SectionTitle(title: 'Cảnh báo gần đây')),
            TextButton(onPressed: onViewAll, child: const Text('Xem tất cả')),
          ],
        ),
        const SizedBox(height: 8),
        for (final alert in alerts.take(3)) ...[
          _AlertCard(alert: alert),
          const SizedBox(height: 8),
        ],
      ],
    );
  }
}

class _AlertCard extends StatelessWidget {
  const _AlertCard({required this.alert});

  final ParentAlert alert;

  IconData get _icon => switch (alert.kind) {
    ParentAlertKind.confirmed => Icons.check_rounded,
    ParentAlertKind.warning => Icons.warning_amber_rounded,
    ParentAlertKind.location => Icons.location_on_outlined,
  };

  Color get _color => switch (alert.kind) {
    ParentAlertKind.confirmed => AppTheme.accentGreen,
    ParentAlertKind.warning => AppTheme.accentOrange,
    ParentAlertKind.location => AppTheme.secondary,
  };

  @override
  Widget build(BuildContext context) {
    return _DashboardCard(
      child: Material(
        color: Colors.transparent,
        child: ListTile(
          leading: CircleAvatar(
            backgroundColor: _color.withValues(alpha: 0.14),
            child: Icon(_icon, color: _color),
          ),
          title: Text(
            alert.title,
            style: const TextStyle(fontWeight: FontWeight.w700),
          ),
          subtitle: Text(alert.timeLabel),
        ),
      ),
    );
  }
}

class _StudentHeader extends StatelessWidget {
  const _StudentHeader({required this.child});

  final ParentChildSummary child;

  @override
  Widget build(BuildContext context) {
    return _DashboardCard(
      primaryBorder: true,
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Row(
          children: [
            const _ChildAvatar(),
            const SizedBox(width: 14),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    child.name,
                    style: Theme.of(context).textTheme.titleMedium?.copyWith(
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                  Text('${child.className} - ${child.schoolName}'),
                  const SizedBox(height: 6),
                  _StatusChip(
                    label: child.statusLabel,
                    color: AppTheme.accentGreen,
                    icon: Icons.check_circle_outline,
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _DocumentTile extends StatelessWidget {
  const _DocumentTile({required this.document});

  final ParentDocumentStatus document;

  @override
  Widget build(BuildContext context) {
    final color = switch (document.status) {
      ParentDocumentStatusKind.ready => AppTheme.accentGreen,
      ParentDocumentStatusKind.pending => AppTheme.accentOrange,
      ParentDocumentStatusKind.missing => AppTheme.accentRed,
    };
    return _InfoCard(
      title: document.title,
      children: [
        _StatusChip(
          label: document.statusLabel,
          color: color,
          icon: Icons.assignment_turned_in_outlined,
        ),
        const SizedBox(height: 10),
        Text(document.note),
        const SizedBox(height: 8),
        _InfoRow(label: 'Người rà soát', value: document.reviewerLabel),
      ],
    );
  }
}

class _AuthorizationTile extends StatelessWidget {
  const _AuthorizationTile({required this.item});

  final ParentAuthorizationSummary item;

  @override
  Widget build(BuildContext context) {
    return _InfoCard(
      title: item.title,
      children: [
        _StatusChip(
          label: item.statusLabel,
          color: _authorizationColor(item.status),
          icon: _authorizationIcon(item.kind),
        ),
        const SizedBox(height: 10),
        Text(item.detail),
        const SizedBox(height: 8),
        _InfoRow(label: 'Xác nhận bởi', value: item.updatedByLabel),
      ],
    );
  }
}

class _ScheduleRow extends StatelessWidget {
  const _ScheduleRow({required this.item});

  final ParentScheduleItem item;

  @override
  Widget build(BuildContext context) {
    final color = switch (item.status) {
      ParentScheduleStatus.completed => AppTheme.accentGreen,
      ParentScheduleStatus.current => AppTheme.secondary,
      ParentScheduleStatus.upcoming => AppTheme.onSurfaceVariant,
    };
    final icon = switch (item.status) {
      ParentScheduleStatus.completed => Icons.check_circle_outline,
      ParentScheduleStatus.current => Icons.radio_button_checked,
      ParentScheduleStatus.upcoming => Icons.circle_outlined,
    };
    return Padding(
      padding: const EdgeInsets.only(bottom: 10),
      child: Row(
        children: [
          Icon(icon, size: 20, color: color),
          const SizedBox(width: 10),
          SizedBox(
            width: 52,
            child: Text(
              item.time,
              style: const TextStyle(fontWeight: FontWeight.w700),
            ),
          ),
          Expanded(child: Text(item.title)),
        ],
      ),
    );
  }
}

class _IncidentTile extends StatelessWidget {
  const _IncidentTile({required this.incident});

  final ParentIncidentReport incident;

  @override
  Widget build(BuildContext context) {
    return _InfoCard(
      title: incident.type,
      children: [
        Wrap(
          spacing: 8,
          runSpacing: 8,
          children: [
            _StatusChip(
              label: incident.severityLabel,
              color: AppTheme.accentOrange,
              icon: Icons.priority_high_rounded,
            ),
            _StatusChip(
              label: incident.statusLabel,
              color: AppTheme.accentGreen,
              icon: Icons.task_alt_outlined,
            ),
          ],
        ),
        const SizedBox(height: 10),
        _InfoRow(label: 'Thời gian', value: incident.timeLabel),
        _InfoRow(label: 'Vị trí', value: incident.locationLabel),
        const SizedBox(height: 8),
        Text(incident.summary),
        const SizedBox(height: 8),
        Text(
          incident.staffNote,
          style: Theme.of(context).textTheme.bodySmall?.copyWith(
            color: AppTheme.onSurfaceVariant,
            height: 1.4,
          ),
        ),
      ],
    );
  }
}

class _MediaSubmissionTile extends StatelessWidget {
  const _MediaSubmissionTile({required this.submission});

  final ParentMediaSubmission submission;

  @override
  Widget build(BuildContext context) {
    return _InfoCard(
      title: submission.activityLabel,
      children: [
        _InfoRow(label: 'Gửi lúc', value: submission.uploadedAtLabel),
        _InfoRow(label: 'Trạng thái', value: submission.statusLabel),
        Text(submission.moderationNote),
      ],
    );
  }
}

class _HistoryTile extends StatelessWidget {
  const _HistoryTile({required this.history});

  final ParentPostTourHistory history;

  @override
  Widget build(BuildContext context) {
    return _InfoCard(
      title: history.tourName,
      children: [
        _InfoRow(label: 'Ngày', value: history.dateLabel),
        _InfoRow(label: 'Lưu trữ', value: history.retentionLabel),
        _InfoRow(label: 'Điểm danh', value: history.attendanceSummary),
        _InfoRow(label: 'Sự cố', value: history.incidentSummary),
        _InfoRow(label: 'Media', value: history.mediaSummary),
      ],
    );
  }
}

class _InfoCard extends StatelessWidget {
  const _InfoCard({required this.children, this.title});

  final String? title;
  final List<Widget> children;

  @override
  Widget build(BuildContext context) {
    return _DashboardCard(
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            if (title != null) ...[
              Text(
                title!,
                style: Theme.of(
                  context,
                ).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.w800),
              ),
              const SizedBox(height: 10),
            ],
            ...children,
          ],
        ),
      ),
    );
  }
}

class _InfoRow extends StatelessWidget {
  const _InfoRow({required this.label, required this.value});

  final String label;
  final String value;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(bottom: 8),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          SizedBox(
            width: 116,
            child: Text(
              label,
              style: Theme.of(context).textTheme.bodySmall?.copyWith(
                color: AppTheme.onSurfaceVariant,
                fontWeight: FontWeight.w700,
              ),
            ),
          ),
          Expanded(
            child: Text(
              value,
              style: Theme.of(context).textTheme.bodyMedium?.copyWith(
                color: AppTheme.onSurface,
                fontWeight: FontWeight.w600,
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _PolicyBanner extends StatelessWidget {
  const _PolicyBanner({required this.icon, required this.text});

  final IconData icon;
  final String text;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: AppTheme.secondaryContainer.withValues(alpha: 0.55),
        borderRadius: BorderRadius.circular(8),
        border: Border.all(color: AppTheme.secondary.withValues(alpha: 0.16)),
      ),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Icon(icon, color: AppTheme.secondary, size: 21),
          const SizedBox(width: 10),
          Expanded(
            child: Text(
              text,
              style: Theme.of(context).textTheme.bodySmall?.copyWith(
                color: AppTheme.onSurface,
                height: 1.35,
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _EmptyPanel extends StatelessWidget {
  const _EmptyPanel({
    required this.icon,
    required this.title,
    required this.description,
    this.actionLabel,
    this.onPressed,
  });

  final IconData icon;
  final String title;
  final String description;
  final String? actionLabel;
  final VoidCallback? onPressed;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 32),
      child: Column(
        children: [
          Icon(icon, size: 52, color: AppTheme.onSurfaceVariant),
          const SizedBox(height: 12),
          Text(
            title,
            textAlign: TextAlign.center,
            style: Theme.of(
              context,
            ).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.w800),
          ),
          const SizedBox(height: 6),
          Text(
            description,
            textAlign: TextAlign.center,
            style: Theme.of(
              context,
            ).textTheme.bodyMedium?.copyWith(color: AppTheme.onSurfaceVariant),
          ),
          if (actionLabel != null && onPressed != null) ...[
            const SizedBox(height: 16),
            FilledButton(onPressed: onPressed, child: Text(actionLabel!)),
          ],
        ],
      ),
    );
  }
}

class _Metric extends StatelessWidget {
  const _Metric({
    required this.label,
    required this.value,
    this.alignment = CrossAxisAlignment.start,
    this.textAlign = TextAlign.start,
  });

  final String label;
  final String value;
  final CrossAxisAlignment alignment;
  final TextAlign textAlign;

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: alignment,
      children: [
        Text(
          label,
          textAlign: textAlign,
          style: Theme.of(
            context,
          ).textTheme.bodySmall?.copyWith(color: AppTheme.onSurfaceVariant),
        ),
        const SizedBox(height: 2),
        Text(
          value,
          textAlign: textAlign,
          style: Theme.of(context).textTheme.titleMedium?.copyWith(
            color: AppTheme.secondary,
            fontWeight: FontWeight.w800,
          ),
        ),
      ],
    );
  }
}

class _StatusChip extends StatelessWidget {
  const _StatusChip({
    required this.label,
    required this.color,
    required this.icon,
  });

  final String label;
  final Color color;
  final IconData icon;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 9, vertical: 6),
      decoration: BoxDecoration(
        color: color.withValues(alpha: 0.1),
        borderRadius: BorderRadius.circular(999),
        border: Border.all(color: color.withValues(alpha: 0.24)),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(icon, size: 15, color: color),
          const SizedBox(width: 5),
          Text(
            label,
            style: Theme.of(context).textTheme.labelSmall?.copyWith(
              color: color,
              fontWeight: FontWeight.w800,
            ),
          ),
        ],
      ),
    );
  }
}

class _SectionTitle extends StatelessWidget {
  const _SectionTitle({required this.title});

  final String title;

  @override
  Widget build(BuildContext context) {
    return Text(
      title,
      style: Theme.of(context).textTheme.titleMedium?.copyWith(
        color: AppTheme.onSurface,
        fontWeight: FontWeight.w800,
      ),
    );
  }
}

class _DashboardCard extends StatelessWidget {
  const _DashboardCard({
    required this.child,
    this.emphasized = false,
    this.primaryBorder = false,
  });

  final Widget child;
  final bool emphasized;
  final bool primaryBorder;

  @override
  Widget build(BuildContext context) {
    return Container(
      decoration: BoxDecoration(
        color: AppTheme.surfaceLowest,
        borderRadius: BorderRadius.circular(8),
        border: Border.all(
          color: primaryBorder
              ? AppTheme.secondary.withValues(alpha: 0.22)
              : AppTheme.surfaceVariant,
          width: emphasized || primaryBorder ? 2 : 1,
        ),
        boxShadow: [
          BoxShadow(
            color: Colors.black.withValues(alpha: emphasized ? 0.09 : 0.05),
            blurRadius: emphasized ? 12 : 6,
            offset: const Offset(0, 3),
          ),
        ],
      ),
      child: child,
    );
  }
}

class _ChildAvatar extends StatelessWidget {
  const _ChildAvatar();

  @override
  Widget build(BuildContext context) {
    return Container(
      width: 58,
      height: 58,
      decoration: const BoxDecoration(
        color: AppTheme.secondaryContainer,
        shape: BoxShape.circle,
      ),
      child: const Icon(
        Icons.child_care_rounded,
        size: 30,
        color: AppTheme.secondary,
      ),
    );
  }
}

class _NotificationIcon extends StatelessWidget {
  const _NotificationIcon({required this.count});

  final int count;

  @override
  Widget build(BuildContext context) {
    return Stack(
      clipBehavior: Clip.none,
      children: [
        const Icon(Icons.notifications_none_rounded),
        if (count > 0)
          Positioned(
            top: -5,
            right: -7,
            child: Container(
              constraints: const BoxConstraints(minWidth: 17, minHeight: 17),
              padding: const EdgeInsets.symmetric(horizontal: 4),
              alignment: Alignment.center,
              decoration: BoxDecoration(
                color: AppTheme.accentRed,
                borderRadius: BorderRadius.circular(999),
                border: Border.all(color: AppTheme.surface, width: 2),
              ),
              child: Text(
                count > 99 ? '99+' : '$count',
                style: const TextStyle(
                  color: Colors.white,
                  fontSize: 9,
                  height: 1,
                  fontWeight: FontWeight.w700,
                ),
              ),
            ),
          ),
      ],
    );
  }
}

class _ParentDrawer extends StatelessWidget {
  const _ParentDrawer({
    required this.onHome,
    required this.onOpen,
    required this.onLogout,
  });

  final VoidCallback onHome;
  final ValueChanged<ParentQuickActionKind> onOpen;
  final VoidCallback onLogout;

  @override
  Widget build(BuildContext context) {
    return Drawer(
      backgroundColor: AppTheme.surfaceLowest,
      child: SafeArea(
        child: Column(
          children: [
            const Padding(
              padding: EdgeInsets.fromLTRB(20, 20, 20, 16),
              child: Align(
                alignment: Alignment.centerLeft,
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      'VENTOURKIDS',
                      style: TextStyle(
                        color: AppTheme.secondary,
                        fontSize: 21,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                    SizedBox(height: 4),
                    Text(
                      'Khu vực phụ huynh',
                      style: TextStyle(color: AppTheme.onSurfaceVariant),
                    ),
                  ],
                ),
              ),
            ),
            const Divider(height: 1),
            Expanded(
              child: ListView(
                padding: EdgeInsets.zero,
                children: [
                  ListTile(
                    leading: const Icon(Icons.home_outlined),
                    title: const Text('Trang chủ'),
                    selected: true,
                    onTap: onHome,
                  ),
                  ListTile(
                    leading: const Icon(Icons.add_link_outlined),
                    title: const Text('Liên kết con'),
                    onTap: () => onOpen(ParentQuickActionKind.linkChild),
                  ),
                  ListTile(
                    leading: const Icon(Icons.person_outline_rounded),
                    title: const Text('Hồ sơ tài khoản'),
                    onTap: () {
                      Navigator.of(context).pop();
                      context.push('/profile');
                    },
                  ),
                  ListTile(
                    leading: const Icon(Icons.child_care_outlined),
                    title: const Text('Hồ sơ con'),
                    onTap: () => onOpen(ParentQuickActionKind.childProfile),
                  ),
                  ListTile(
                    leading: const Icon(Icons.verified_user_outlined),
                    title: const Text('Ủy quyền'),
                    onTap: () => onOpen(ParentQuickActionKind.authorizations),
                  ),
                  ListTile(
                    leading: const Icon(Icons.route_outlined),
                    title: const Text('Chuyến đi'),
                    onTap: () => onOpen(ParentQuickActionKind.tripInfo),
                  ),
                  ListTile(
                    leading: const Icon(Icons.face_retouching_natural_outlined),
                    title: const Text('Dang ky khuon mat'),
                    onTap: () => onOpen(ParentQuickActionKind.faceEnroll),
                  ),
                  ListTile(
                    leading: const Icon(Icons.photo_library_outlined),
                    title: const Text('Media'),
                    onTap: () => onOpen(ParentQuickActionKind.media),
                  ),
                  ListTile(
                    leading: const Icon(Icons.health_and_safety_outlined),
                    title: const Text('Bao cao su co'),
                    onTap: () => onOpen(ParentQuickActionKind.incidents),
                  ),
                  ListTile(
                    leading: const Icon(Icons.history_outlined),
                    title: const Text('Lịch sử sau tour'),
                    onTap: () => onOpen(ParentQuickActionKind.postTourHistory),
                  ),
                  ListTile(
                    leading: const Icon(Icons.location_on_outlined),
                    title: const Text('Theo dõi hành trình'),
                    onTap: () {
                      Navigator.of(context).pop();
                      context.go('/tracking');
                    },
                  ),
                ],
              ),
            ),
            const Divider(height: 1),
            ListTile(
              leading: const Icon(Icons.logout_rounded),
              title: const Text('Đăng xuất'),
              onTap: onLogout,
            ),
            const SizedBox(height: 8),
          ],
        ),
      ),
    );
  }
}

Color _authorizationColor(ParentAuthorizationStatus status) {
  return switch (status) {
    ParentAuthorizationStatus.authorized => AppTheme.accentGreen,
    ParentAuthorizationStatus.notAuthorized => AppTheme.accentRed,
    ParentAuthorizationStatus.pending => AppTheme.accentOrange,
    ParentAuthorizationStatus.notApplicable => AppTheme.onSurfaceVariant,
  };
}

IconData _authorizationIcon(ParentAuthorizationKind kind) {
  return switch (kind) {
    ParentAuthorizationKind.face => Icons.face_retouching_natural_outlined,
    ParentAuthorizationKind.media => Icons.photo_library_outlined,
    ParentAuthorizationKind.livestream => Icons.live_tv_outlined,
    ParentAuthorizationKind.tracker => Icons.sensors_outlined,
  };
}
