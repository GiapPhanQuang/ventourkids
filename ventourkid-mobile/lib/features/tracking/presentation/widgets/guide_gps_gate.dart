import 'dart:async';

import 'package:flutter/material.dart';
import 'package:geolocator/geolocator.dart';

import '../../data/datasources/tracking_remote_data_source.dart';
import '../../data/services/guide_location_tracking_service.dart';
import '../../domain/guide_gps_gate.dart';

GuideGpsPermission mapLocationPermission(LocationPermission permission) {
  return switch (permission) {
    LocationPermission.always || LocationPermission.whileInUse =>
      GuideGpsPermission.granted,
    LocationPermission.deniedForever => GuideGpsPermission.deniedForever,
    LocationPermission.denied || LocationPermission.unableToDetermine =>
      GuideGpsPermission.denied,
  };
}

/// Hard-blocks GPS off / permission denied. Indoor no-lock requires a reason
/// that is sent to TM immediately, then the itinerary action may continue.
Future<bool> ensureGuideGpsForItineraryAction({
  required BuildContext context,
  required GuideLocationTrackingService tracking,
  required TrackingRemoteDataSource remote,
  required String operationPlanId,
  required String actionLabel,
  String? checkpointId,
}) async {
  unawaited(tracking.sync());

  final serviceEnabled = await Geolocator.isLocationServiceEnabled();
  var permission = await Geolocator.checkPermission();
  if (permission == LocationPermission.denied) {
    permission = await Geolocator.requestPermission();
  }

  if (serviceEnabled &&
      mapLocationPermission(permission) == GuideGpsPermission.granted) {
    await tracking.tryRefreshFix();
  }

  if (!context.mounted) return false;

  final classified = classifyGuideGps(
    serviceEnabled: serviceEnabled,
    permission: mapLocationPermission(permission),
    lastFixAt: tracking.lastFixAt,
    now: DateTime.now(),
  );

  switch (classified.kind) {
    case GuideGpsGateKind.allow:
      return true;
    case GuideGpsGateKind.blockedServiceOff:
      await _showBlockedDialog(
        context,
        title: 'Cần bật GPS',
        message:
            'Bật dịch vụ vị trí trên điện thoại rồi mới $actionLabel. '
            'Không thể bỏ qua bước này.',
        openSettings: () => Geolocator.openLocationSettings(),
      );
      return false;
    case GuideGpsGateKind.blockedPermission:
      await _showBlockedDialog(
        context,
        title: 'Cần quyền vị trí',
        message:
            'Cho phép VentourKids dùng vị trí (luôn hoặc khi dùng app) rồi mới $actionLabel. '
            'Không thể bỏ qua bước này.',
        openSettings: () => Geolocator.openAppSettings(),
      );
      return false;
    case GuideGpsGateKind.needsOverride:
      final reason = await showDialog<String>(
        context: context,
        barrierDismissible: false,
        builder: (context) => const _GpsGapReasonDialog(),
      );
      if (reason == null || !context.mounted) return false;
      try {
        await remote.postGpsGapReport(
          operationPlanId: operationPlanId,
          reason: reason,
          action: actionLabel,
          checkpointId: checkpointId,
        );
        return true;
      } on Object catch (error) {
        if (context.mounted) {
          ScaffoldMessenger.of(context).showSnackBar(
            SnackBar(
              content: Text(
                'Chưa gửi được cảnh báo GPS cho điều hành: $error',
              ),
            ),
          );
        }
        return false;
      }
  }
}

Future<void> _showBlockedDialog(
  BuildContext context, {
  required String title,
  required String message,
  required Future<bool> Function() openSettings,
}) {
  return showDialog<void>(
    context: context,
    barrierDismissible: false,
    builder: (context) => AlertDialog(
      title: Text(title),
      content: Text(message),
      actions: [
        TextButton(
          onPressed: () => Navigator.of(context).pop(),
          child: const Text('Đóng'),
        ),
        FilledButton(
          onPressed: () async {
            await openSettings();
            if (context.mounted) Navigator.of(context).pop();
          },
          child: const Text('Mở Cài đặt'),
        ),
      ],
    ),
  );
}

class _GpsGapReasonDialog extends StatefulWidget {
  const _GpsGapReasonDialog();

  @override
  State<_GpsGapReasonDialog> createState() => _GpsGapReasonDialogState();
}

class _GpsGapReasonDialogState extends State<_GpsGapReasonDialog> {
  final _controller = TextEditingController();
  String? _error;

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  void _submit() {
    final reason = _controller.text.trim();
    if (reason.length < 3) {
      setState(() => _error = 'Nhập lý do (ít nhất 3 ký tự). Điều hành sẽ nhận cảnh báo ngay.');
      return;
    }
    Navigator.of(context).pop(reason);
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: const Text('GPS chưa lock được vị trí'),
      content: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          const Text(
            'GPS đang bật nhưng chưa có vị trí mới (trong nhà, hầm, nhiễu). '
            'Nhập lý do để tiếp tục — điều hành được báo ngay, không bỏ qua im lặng.',
          ),
          const SizedBox(height: 12),
          TextField(
            controller: _controller,
            autofocus: true,
            maxLength: 240,
            minLines: 2,
            maxLines: 4,
            decoration: InputDecoration(
              labelText: 'Lý do *',
              hintText: 'Ví dụ: Đang trong nhà chờ HS, GPS không lock',
              border: const OutlineInputBorder(),
              errorText: _error,
            ),
            onChanged: (_) {
              if (_error != null) setState(() => _error = null);
            },
          ),
        ],
      ),
      actions: [
        TextButton(
          onPressed: () => Navigator.of(context).pop(),
          child: const Text('Hủy'),
        ),
        FilledButton(
          onPressed: _submit,
          child: const Text('Gửi và tiếp tục'),
        ),
      ],
    );
  }
}
