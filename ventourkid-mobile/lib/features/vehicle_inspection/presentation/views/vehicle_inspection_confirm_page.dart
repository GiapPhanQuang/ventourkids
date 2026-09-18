import 'dart:async';
import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:image_picker/image_picker.dart';

import '../../../../app/providers.dart';
import '../../../../core/network/api_exception.dart';
import '../../../../shared/theme/app_theme.dart';
import '../../../../shared/widgets/app_back_leading.dart';
import '../../../../shared/widgets/app_button.dart';
import '../../domain/vehicle_inspection_checklist.dart';

/// Teacher confirmation of vehicle safety checklist, signed with OTP.
class VehicleInspectionConfirmPage extends ConsumerStatefulWidget {
  const VehicleInspectionConfirmPage({
    super.key,
    required this.tourId,
    required this.planItemId,
    this.operationVehicleId,
    this.vehicleLabel,
    this.itemTitle,
  });

  final String tourId;
  final String planItemId;
  final String? operationVehicleId;
  final String? vehicleLabel;
  final String? itemTitle;

  @override
  ConsumerState<VehicleInspectionConfirmPage> createState() =>
      _VehicleInspectionConfirmPageState();
}

class _VehicleInspectionConfirmPageState
    extends ConsumerState<VehicleInspectionConfirmPage>
    with WidgetsBindingObserver {
  static const _otpLength = 6;

  final Map<String, bool> _checks = {
    for (final item in kVehicleInspectionChecklist) item.key: false,
  };
  final Map<String, XFile> _evidencePhotos = {};
  final _otpController = TextEditingController();
  final _otpFocusNode = FocusNode();
  final _reasonController = TextEditingController();
  final _picker = ImagePicker();

  Timer? _timer;
  int _secondsLeft = 0;
  bool _sendingOtp = false;
  bool _submitting = false;
  bool _otpSent = false;
  bool _submitted = false;
  String? _maskedDestination;
  String _deliveryChannel = 'EMAIL';
  String? _error;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _reasonController.addListener(() => setState(() => _error = null));
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _timer?.cancel();
    _otpController.dispose();
    _otpFocusNode.dispose();
    _reasonController.dispose();
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.paused ||
        state == AppLifecycleState.inactive ||
        state == AppLifecycleState.hidden) {
      _otpFocusNode.unfocus();
    }
  }

  bool get _allChecked => _checks.values.every((v) => v);
  bool get _hasUnchecked => _checks.values.any((v) => !v);
  List<String> get _failedKeys => _checks.entries
      .where((e) => !e.value)
      .map((e) => e.key)
      .toList(growable: false);
  bool get _hasEvidenceForFailed =>
      _failedKeys.every((key) => _evidencePhotos.containsKey(key));
  int get _checkedCount => _checks.values.where((v) => v).length;
  String get _otp => _otpController.text;
  bool get _isOtpComplete => RegExp(r'^\d{6}$').hasMatch(_otp);
  String get _timerText => '00:${_secondsLeft.toString().padLeft(2, '0')}';
  String get _reason => _reasonController.text.trim();
  bool get _canSendOtp =>
      (_allChecked ||
          (_hasUnchecked && _reason.isNotEmpty && _hasEvidenceForFailed)) &&
      !_sendingOtp;
  bool get _canSubmitPass =>
      _allChecked && _otpSent && _isOtpComplete && !_submitting;
  bool get _canSubmitFail =>
      _hasUnchecked &&
      _reason.isNotEmpty &&
      _hasEvidenceForFailed &&
      _otpSent &&
      _isOtpComplete &&
      !_submitting;

  void _toggleCheck(String key, bool? value) {
    setState(() {
      _checks[key] = value ?? false;
      if (_checks[key] == true) {
        _evidencePhotos.remove(key);
      }
      _error = null;
    });
  }

  Future<void> _pickEvidence(String checkKey, {required bool camera}) async {
    final file = await _picker.pickImage(
      source: camera ? ImageSource.camera : ImageSource.gallery,
      imageQuality: 85,
      maxWidth: 1600,
    );
    if (file == null) return;
    setState(() {
      _evidencePhotos[checkKey] = file;
      _error = null;
    });
  }

  void _startCooldown([int seconds = 59]) {
    _timer?.cancel();
    setState(() => _secondsLeft = seconds);
    _timer = Timer.periodic(const Duration(seconds: 1), (timer) {
      if (_secondsLeft <= 0) {
        timer.cancel();
        return;
      }
      setState(() => _secondsLeft--);
    });
  }

  void _onOtpChanged(String value) {
    final digits = value.replaceAll(RegExp(r'\D'), '');
    final clipped = digits.length > _otpLength
        ? digits.substring(0, _otpLength)
        : digits;
    if (clipped != value) {
      _otpController.value = TextEditingValue(
        text: clipped,
        selection: TextSelection.collapsed(offset: clipped.length),
      );
    }
    setState(() {
      _submitted = false;
      _error = null;
    });
  }

  Future<void> _sendOtp() async {
    if (!_allChecked && !(_hasUnchecked && _reason.isNotEmpty)) {
      setState(() {
        _error = _hasUnchecked
            ? 'Ghi lý do không đạt trước khi gửi OTP.'
            : 'Đánh dấu đủ hạng mục để ký đạt, hoặc bỏ tick + ghi lý do để ký không đạt.';
      });
      return;
    }
    setState(() {
      _sendingOtp = true;
      _error = null;
    });
    try {
      final result = await ref
          .read(offlineAttendanceRepositoryProvider)
          .sendVehicleInspectionOtp(
            tourId: widget.tourId,
            planItemId: widget.planItemId,
            operationVehicleId: widget.operationVehicleId,
          );
      if (!mounted) return;
      setState(() {
        _otpSent = true;
        _maskedDestination = result.maskedDestination;
        _deliveryChannel = result.deliveryChannel;
        _sendingOtp = false;
      });
      _startCooldown(result.cooldownSeconds > 0 ? result.cooldownSeconds : 59);
      _otpController.clear();
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (mounted) _otpFocusNode.requestFocus();
      });
    } on Object catch (error) {
      if (!mounted) return;
      final api = ApiException.maybeFrom(error);
      setState(() {
        _sendingOtp = false;
        _error =
            api?.message ??
            error.toString().replaceFirst('Exception: ', '');
      });
    }
  }

  Future<void> _confirm() async {
    setState(() {
      _submitted = true;
      _error = null;
    });
    if (!_allChecked) {
      setState(() {
        _error = 'Cần đánh dấu đủ checklist an toàn xe để ký đạt.';
      });
      return;
    }
    if (!_otpSent) {
      setState(() {
        _error = 'Vui lòng gửi mã OTP để ký xác nhận.';
      });
      return;
    }
    if (!_isOtpComplete) {
      setState(() {
        _error = 'Vui lòng nhập đủ 6 chữ số OTP.';
      });
      return;
    }

    setState(() => _submitting = true);
    try {
      await ref.read(offlineAttendanceRepositoryProvider).confirmVehicleInspection(
            tourId: widget.tourId,
            planItemId: widget.planItemId,
            operationVehicleId: widget.operationVehicleId,
            otpCode: _otp,
            checks: Map<String, bool>.from(_checks),
          );
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text('Đã xác nhận kiểm tra xe thành công.'),
          behavior: SnackBarBehavior.floating,
        ),
      );
      context.pop(true);
    } on Object catch (error) {
      if (!mounted) return;
      final api = ApiException.maybeFrom(error);
      setState(() {
        _submitting = false;
        _error =
            api?.message ??
            error.toString().replaceFirst('Exception: ', '');
      });
    }
  }

  Future<void> _fail() async {
    setState(() {
      _submitted = true;
      _error = null;
    });
    if (!_hasUnchecked) {
      setState(() {
        _error =
            'Xe không đạt cần ít nhất một hạng mục chưa đạt. Nếu đủ hạng mục, hãy ký đạt.';
      });
      return;
    }
    if (_reason.isEmpty) {
      setState(() {
        _error = 'Vui lòng ghi rõ lý do xe không đảm bảo an toàn.';
      });
      return;
    }
    if (!_hasEvidenceForFailed) {
      setState(() {
        _error =
            'Chụp ảnh bằng chứng cho từng hạng mục không đạt (nhà trường và vận hành sẽ xem được).';
      });
      return;
    }
    if (!_otpSent) {
      setState(() {
        _error = 'Vui lòng gửi mã OTP để ký biên bản không đạt.';
      });
      return;
    }
    if (!_isOtpComplete) {
      setState(() {
        _error = 'Vui lòng nhập đủ 6 chữ số OTP.';
      });
      return;
    }

    setState(() => _submitting = true);
    try {
      final keys = _failedKeys;
      await ref.read(offlineAttendanceRepositoryProvider).failVehicleInspection(
            tourId: widget.tourId,
            planItemId: widget.planItemId,
            operationVehicleId: widget.operationVehicleId,
            otpCode: _otp,
            checks: Map<String, bool>.from(_checks),
            reason: _reason,
            photoCheckKeys: keys,
            photoPaths: [
              for (final key in keys) _evidencePhotos[key]!.path,
            ],
          );
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text(
            'Đã ký xe không đạt kèm ảnh bằng chứng. Vận hành sẽ đổi xe — không xuất phát trên xe này.',
          ),
          behavior: SnackBarBehavior.floating,
        ),
      );
      context.pop({'failed': true});
    } on Object catch (error) {
      if (!mounted) return;
      final api = ApiException.maybeFrom(error);
      setState(() {
        _submitting = false;
        _error =
            api?.message ??
            error.toString().replaceFirst('Exception: ', '');
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final title = (widget.itemTitle ?? '').trim().isEmpty
        ? 'Kiểm tra tình trạng xe'
        : widget.itemTitle!.trim();
    final vehicle = (widget.vehicleLabel ?? '').trim();
    final progress = _checkedCount / kVehicleInspectionChecklist.length;

    return Scaffold(
      backgroundColor: AppTheme.surfaceLight,
      appBar: AppBar(
        backgroundColor: AppTheme.surface,
        foregroundColor: AppTheme.ink,
        elevation: 0,
        scrolledUnderElevation: 0.5,
        leading: buildAppBackLeading(context),
        title: const Text(
          'Xác nhận kiểm tra xe',
          style: TextStyle(fontWeight: FontWeight.w700, fontSize: 17),
        ),
      ),
      body: Column(
        children: [
          Expanded(
            child: ListView(
              padding: const EdgeInsets.fromLTRB(
                AppTheme.spaceMd,
                AppTheme.spaceMd,
                AppTheme.spaceMd,
                AppTheme.spaceLg,
              ),
              children: [
                _HeroHeader(
                  title: title,
                  vehicleLabel: vehicle.isEmpty ? null : vehicle,
                  progress: progress,
                  checkedCount: _checkedCount,
                  total: kVehicleInspectionChecklist.length,
                ),
                const SizedBox(height: AppTheme.spaceLg),
                Text(
                  '1. Checklist an toàn',
                  style: Theme.of(context).textTheme.titleMedium?.copyWith(
                        color: AppTheme.ink,
                        fontWeight: FontWeight.w700,
                      ),
                ),
                const SizedBox(height: AppTheme.spaceXs),
                Text(
                  'Giáo viên xác nhận từng hạng mục trước khi ký bằng OTP.',
                  style: Theme.of(context).textTheme.bodyMedium?.copyWith(
                        color: AppTheme.onSurfaceVariant,
                        height: 1.4,
                      ),
                ),
                const SizedBox(height: AppTheme.spaceMd),
                for (var i = 0; i < kVehicleInspectionChecklist.length; i++) ...[
                  _ChecklistTile(
                    step: i + 1,
                    item: kVehicleInspectionChecklist[i],
                    checked: _checks[kVehicleInspectionChecklist[i].key] ?? false,
                    onChanged: (value) =>
                        _toggleCheck(kVehicleInspectionChecklist[i].key, value),
                  ),
                  if (!(_checks[kVehicleInspectionChecklist[i].key] ?? false)) ...[
                    const SizedBox(height: AppTheme.spaceXs),
                    _EvidencePhotoRow(
                      item: kVehicleInspectionChecklist[i],
                      photo: _evidencePhotos[kVehicleInspectionChecklist[i].key],
                      onCamera: () => _pickEvidence(
                        kVehicleInspectionChecklist[i].key,
                        camera: true,
                      ),
                      onGallery: () => _pickEvidence(
                        kVehicleInspectionChecklist[i].key,
                        camera: false,
                      ),
                      onClear: () => setState(() {
                        _evidencePhotos.remove(kVehicleInspectionChecklist[i].key);
                      }),
                    ),
                  ],
                  const SizedBox(height: AppTheme.spaceSm),
                ],
                const SizedBox(height: AppTheme.spaceMd),
                Text(
                  'Lý do không đạt (bắt buộc nếu ký không đạt)',
                  style: Theme.of(context).textTheme.titleSmall?.copyWith(
                        fontWeight: FontWeight.w700,
                        color: AppTheme.ink,
                      ),
                ),
                const SizedBox(height: AppTheme.spaceSm),
                TextField(
                  controller: _reasonController,
                  maxLines: 3,
                  maxLength: 2000,
                  decoration: InputDecoration(
                    hintText:
                        'Ví dụ: thiếu cảnh báo chống bỏ quên, dây đai hỏng…',
                    filled: true,
                    fillColor: AppTheme.surface,
                    border: OutlineInputBorder(
                      borderRadius: BorderRadius.circular(AppTheme.radiusMd),
                    ),
                  ),
                ),
                if (_hasUnchecked) ...[
                  const SizedBox(height: AppTheme.spaceSm),
                  Text(
                    'Mỗi hạng mục không đạt cần 1 ảnh bằng chứng — nhà trường và công ty vận hành sẽ xem được trên kế hoạch.',
                    style: Theme.of(context).textTheme.bodySmall?.copyWith(
                          color: AppTheme.onSurfaceVariant,
                          height: 1.35,
                        ),
                  ),
                ],
                const SizedBox(height: AppTheme.spaceMd),
                _OtpSignatureSection(
                  unlocked: _canSendOtp || _otpSent,
                  otpSent: _otpSent,
                  sendingOtp: _sendingOtp,
                  secondsLeft: _secondsLeft,
                  timerText: _timerText,
                  maskedDestination: _maskedDestination,
                  deliveryChannel: _deliveryChannel,
                  otpController: _otpController,
                  otpFocusNode: _otpFocusNode,
                  otpLength: _otpLength,
                  submitted: _submitted,
                  isOtpComplete: _isOtpComplete,
                  onSendOtp: _sendOtp,
                  onOtpChanged: _onOtpChanged,
                  unlockHint: _allChecked
                      ? 'Hoàn tất checklist để mở bước ký OTP đạt.'
                      : 'Bỏ tick hạng mục lỗi + ghi lý do + chụp ảnh bằng chứng để mở OTP ký không đạt.',
                ),
                if (_error != null) ...[
                  const SizedBox(height: AppTheme.spaceMd),
                  Semantics(
                    liveRegion: true,
                    child: Container(
                      width: double.infinity,
                      padding: const EdgeInsets.all(AppTheme.spaceMd),
                      decoration: BoxDecoration(
                        color: AppTheme.errorContainer,
                        borderRadius: BorderRadius.circular(AppTheme.radiusMd),
                        border: Border.all(
                          color: AppTheme.accentRed.withValues(alpha: 0.35),
                        ),
                      ),
                      child: Row(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          const Icon(
                            Icons.error_outline,
                            color: AppTheme.accentRed,
                            size: 20,
                          ),
                          const SizedBox(width: AppTheme.spaceSm),
                          Expanded(
                            child: Text(
                              _error!,
                              style: const TextStyle(
                                color: AppTheme.accentRed,
                                fontWeight: FontWeight.w600,
                                height: 1.35,
                              ),
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),
                ],
              ],
            ),
          ),
          _BottomConfirmBar(
            canPass: _canSubmitPass,
            canFail: _canSubmitFail,
            isLoading: _submitting,
            allChecked: _allChecked,
            hasUnchecked: _hasUnchecked,
            reasonReady: _reason.isNotEmpty,
            evidenceReady: _hasEvidenceForFailed,
            otpReady: _otpSent && _isOtpComplete,
            onConfirm: _confirm,
            onFail: _fail,
          ),
        ],
      ),
    );
  }
}

class _HeroHeader extends StatelessWidget {
  const _HeroHeader({
    required this.title,
    required this.progress,
    required this.checkedCount,
    required this.total,
    this.vehicleLabel,
  });

  final String title;
  final String? vehicleLabel;
  final double progress;
  final int checkedCount;
  final int total;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(AppTheme.spaceLg),
      decoration: BoxDecoration(
        gradient: const LinearGradient(
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
          colors: [Color(0xFFEFF6FF), Color(0xFFFFF7ED)],
        ),
        borderRadius: BorderRadius.circular(AppTheme.radiusXl),
        border: Border.all(color: AppTheme.primarySoft),
        boxShadow: AppTheme.shadowSm,
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Container(
                width: 48,
                height: 48,
                decoration: BoxDecoration(
                  color: AppTheme.surface,
                  borderRadius: BorderRadius.circular(AppTheme.radiusMd),
                  border: Border.all(color: AppTheme.primarySoft),
                ),
                child: const Icon(
                  Icons.directions_bus_filled_outlined,
                  color: AppTheme.primary,
                ),
              ),
              const SizedBox(width: AppTheme.spaceMd),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      title,
                      style: Theme.of(context).textTheme.titleMedium?.copyWith(
                            fontWeight: FontWeight.w700,
                            color: AppTheme.ink,
                          ),
                    ),
                    if (vehicleLabel != null) ...[
                      const SizedBox(height: 4),
                      Text(
                        'Xe: $vehicleLabel',
                        style: Theme.of(context).textTheme.bodyMedium?.copyWith(
                              color: AppTheme.onSurfaceVariant,
                              fontWeight: FontWeight.w600,
                            ),
                      ),
                    ],
                  ],
                ),
              ),
            ],
          ),
          const SizedBox(height: AppTheme.spaceMd),
          ClipRRect(
            borderRadius: BorderRadius.circular(AppTheme.radiusPill),
            child: LinearProgressIndicator(
              value: progress,
              minHeight: 8,
              backgroundColor: AppTheme.neutral200,
              color: progress >= 1 ? AppTheme.accentGreen : AppTheme.primary,
            ),
          ),
          const SizedBox(height: AppTheme.spaceSm),
          Text(
            '$checkedCount/$total hạng mục đã xác nhận',
            style: Theme.of(context).textTheme.labelMedium?.copyWith(
                  color: AppTheme.onSurfaceVariant,
                  fontWeight: FontWeight.w700,
                ),
          ),
        ],
      ),
    );
  }
}

class _EvidencePhotoRow extends StatelessWidget {
  const _EvidencePhotoRow({
    required this.item,
    required this.photo,
    required this.onCamera,
    required this.onGallery,
    required this.onClear,
  });

  final VehicleInspectionCheckItem item;
  final XFile? photo;
  final VoidCallback onCamera;
  final VoidCallback onGallery;
  final VoidCallback onClear;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(AppTheme.spaceSm),
      decoration: BoxDecoration(
        color: const Color(0xFFFFF1F2),
        borderRadius: BorderRadius.circular(AppTheme.radiusMd),
        border: Border.all(color: AppTheme.accentRed.withValues(alpha: 0.25)),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            'Ảnh bằng chứng · ${item.title}',
            style: const TextStyle(
              fontWeight: FontWeight.w700,
              fontSize: 13,
              color: AppTheme.accentRed,
            ),
          ),
          const SizedBox(height: AppTheme.spaceXs),
          if (photo != null) ...[
            ClipRRect(
              borderRadius: BorderRadius.circular(AppTheme.radiusSm),
              child: Image.file(
                File(photo!.path),
                height: 120,
                width: double.infinity,
                fit: BoxFit.cover,
              ),
            ),
            const SizedBox(height: AppTheme.spaceXs),
            TextButton.icon(
              onPressed: onClear,
              icon: const Icon(Icons.delete_outline, size: 18),
              label: const Text('Xóa ảnh'),
            ),
          ] else
            Row(
              children: [
                Expanded(
                  child: OutlinedButton.icon(
                    onPressed: onCamera,
                    icon: const Icon(Icons.photo_camera_outlined, size: 18),
                    label: const Text('Chụp'),
                  ),
                ),
                const SizedBox(width: AppTheme.spaceSm),
                Expanded(
                  child: OutlinedButton.icon(
                    onPressed: onGallery,
                    icon: const Icon(Icons.photo_library_outlined, size: 18),
                    label: const Text('Thư viện'),
                  ),
                ),
              ],
            ),
        ],
      ),
    );
  }
}

class _ChecklistTile extends StatelessWidget {
  const _ChecklistTile({
    required this.step,
    required this.item,
    required this.checked,
    required this.onChanged,
  });

  final int step;
  final VehicleInspectionCheckItem item;
  final bool checked;
  final ValueChanged<bool?> onChanged;

  @override
  Widget build(BuildContext context) {
    return AnimatedContainer(
      duration: AppTheme.motionNormal,
      curve: Curves.easeOut,
      decoration: BoxDecoration(
        color: AppTheme.surface,
        borderRadius: BorderRadius.circular(AppTheme.radiusLg),
        border: Border.all(
          color: checked
              ? AppTheme.accentGreen.withValues(alpha: 0.45)
              : AppTheme.neutral200,
          width: checked ? 1.5 : 1,
        ),
        boxShadow: checked ? AppTheme.shadowSm : null,
      ),
      child: Material(
        color: Colors.transparent,
        child: InkWell(
          borderRadius: BorderRadius.circular(AppTheme.radiusLg),
          onTap: () => onChanged(!checked),
          child: Padding(
            padding: const EdgeInsets.symmetric(
              horizontal: AppTheme.spaceSm,
              vertical: AppTheme.spaceSm,
            ),
            child: Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                AnimatedContainer(
                  duration: AppTheme.motionFast,
                  width: 44,
                  height: 44,
                  margin: const EdgeInsets.only(
                    left: AppTheme.spaceXs,
                    top: AppTheme.spaceXs,
                  ),
                  decoration: BoxDecoration(
                    color: checked
                        ? AppTheme.accentGreen.withValues(alpha: 0.12)
                        : AppTheme.primarySoft,
                    borderRadius: BorderRadius.circular(AppTheme.radiusMd),
                  ),
                  child: Center(
                    child: checked
                        ? const Icon(
                            Icons.check_rounded,
                            color: AppTheme.accentGreen,
                            size: 22,
                          )
                        : Text(
                            '$step',
                            style: const TextStyle(
                              color: AppTheme.primary,
                              fontSize: 16,
                              fontWeight: FontWeight.w800,
                            ),
                          ),
                  ),
                ),
                Expanded(
                  child: CheckboxListTile(
                    value: checked,
                    onChanged: onChanged,
                    contentPadding: const EdgeInsets.only(
                      left: AppTheme.spaceSm,
                      right: AppTheme.spaceXs,
                    ),
                    controlAffinity: ListTileControlAffinity.trailing,
                    activeColor: AppTheme.accentGreen,
                    title: Text(
                      '$step. ${item.title}',
                      style: TextStyle(
                        fontWeight: FontWeight.w700,
                        color: AppTheme.ink,
                        decoration:
                            checked ? TextDecoration.lineThrough : null,
                        decorationColor:
                            AppTheme.onSurfaceVariant.withValues(alpha: 0.5),
                      ),
                    ),
                    subtitle: Padding(
                      padding: const EdgeInsets.only(top: 4),
                      child: Text(
                        item.subtitle,
                        style: const TextStyle(
                          color: AppTheme.onSurfaceVariant,
                          height: 1.35,
                          fontSize: 13,
                        ),
                      ),
                    ),
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _OtpSignatureSection extends StatelessWidget {
  const _OtpSignatureSection({
    required this.unlocked,
    required this.otpSent,
    required this.sendingOtp,
    required this.secondsLeft,
    required this.timerText,
    required this.otpController,
    required this.otpFocusNode,
    required this.otpLength,
    required this.submitted,
    required this.isOtpComplete,
    required this.onSendOtp,
    required this.onOtpChanged,
    required this.deliveryChannel,
    this.maskedDestination,
    this.unlockHint = 'Hoàn tất checklist để mở bước ký OTP.',
  });

  final bool unlocked;
  final bool otpSent;
  final bool sendingOtp;
  final int secondsLeft;
  final String timerText;
  final String? maskedDestination;
  final String deliveryChannel;
  final TextEditingController otpController;
  final FocusNode otpFocusNode;
  final int otpLength;
  final bool submitted;
  final bool isOtpComplete;
  final VoidCallback onSendOtp;
  final ValueChanged<String> onOtpChanged;
  final String unlockHint;

  bool get _viaEmail => deliveryChannel.toUpperCase() == 'EMAIL';

  @override
  Widget build(BuildContext context) {
    return AnimatedOpacity(
      duration: AppTheme.motionNormal,
      opacity: unlocked ? 1 : 0.55,
      child: Container(
        width: double.infinity,
        padding: const EdgeInsets.all(AppTheme.spaceLg),
        decoration: BoxDecoration(
          color: AppTheme.surface,
          borderRadius: BorderRadius.circular(AppTheme.radiusXl),
          border: Border.all(
            color: unlocked
                ? AppTheme.cta.withValues(alpha: 0.35)
                : AppTheme.neutral200,
          ),
          boxShadow: AppTheme.shadowSm,
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Container(
                  width: 40,
                  height: 40,
                  decoration: BoxDecoration(
                    color: const Color(0xFFFFF7ED),
                    borderRadius: BorderRadius.circular(AppTheme.radiusMd),
                  ),
                  child: const Icon(
                    Icons.draw_outlined,
                    color: AppTheme.cta,
                    size: 22,
                  ),
                ),
                const SizedBox(width: AppTheme.spaceMd),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        '2. Chữ ký xác nhận bằng OTP',
                        style: Theme.of(context).textTheme.titleSmall?.copyWith(
                              fontWeight: FontWeight.w700,
                              color: AppTheme.ink,
                            ),
                      ),
                      const SizedBox(height: 2),
                      Text(
                        unlocked
                            ? 'Mã OTP được gửi qua email.'
                            : unlockHint,
                        style: Theme.of(context).textTheme.bodySmall?.copyWith(
                              color: AppTheme.onSurfaceVariant,
                              height: 1.35,
                            ),
                      ),
                    ],
                  ),
                ),
              ],
            ),
            const SizedBox(height: AppTheme.spaceMd),
            AppButton(
              label: sendingOtp
                  ? 'Đang gửi…'
                  : otpSent
                      ? 'Gửi lại mã OTP'
                      : 'Gửi mã OTP xác nhận',
              onPressed: (!unlocked || sendingOtp || secondsLeft > 0)
                  ? null
                  : onSendOtp,
              isLoading: sendingOtp,
              variant: AppButtonVariant.tonal,
              icon: Icons.mark_email_read_outlined,
            ),
            if (secondsLeft > 0) ...[
              const SizedBox(height: AppTheme.spaceSm),
              Row(
                children: [
                  const Icon(
                    Icons.schedule,
                    size: 16,
                    color: AppTheme.cta,
                  ),
                  const SizedBox(width: 6),
                  Text(
                    'Gửi lại sau $timerText',
                    style: const TextStyle(
                      color: AppTheme.cta,
                      fontWeight: FontWeight.w700,
                      fontSize: 13,
                    ),
                  ),
                ],
              ),
            ],
            if (otpSent && maskedDestination != null) ...[
              const SizedBox(height: AppTheme.spaceMd),
              Container(
                width: double.infinity,
                padding: const EdgeInsets.all(AppTheme.spaceMd),
                decoration: BoxDecoration(
                  color: AppTheme.accentGreen.withValues(alpha: 0.08),
                  borderRadius: BorderRadius.circular(AppTheme.radiusMd),
                  border: Border.all(
                    color: AppTheme.accentGreen.withValues(alpha: 0.25),
                  ),
                ),
                child: Row(
                  children: [
                    Icon(
                      _viaEmail
                          ? Icons.mark_email_read_outlined
                          : Icons.mark_email_read_outlined,
                      color: AppTheme.accentGreen,
                      size: 18,
                    ),
                    const SizedBox(width: AppTheme.spaceSm),
                    Expanded(
                      child: Text(
                        'Đã gửi mã OTP qua email tới $maskedDestination',
                        style: const TextStyle(
                          color: AppTheme.ink,
                          fontWeight: FontWeight.w600,
                          fontSize: 13,
                        ),
                      ),
                    ),
                  ],
                ),
              ),
            ],
            if (otpSent) ...[
              const SizedBox(height: AppTheme.spaceLg),
              Text(
                'Nhập mã 6 số',
                style: Theme.of(context).textTheme.labelLarge?.copyWith(
                      color: AppTheme.ink,
                    ),
              ),
              const SizedBox(height: AppTheme.spaceSm),
              _OtpCodeInput(
                controller: otpController,
                focusNode: otpFocusNode,
                length: otpLength,
                hasError: submitted && !isOtpComplete,
                onChanged: onOtpChanged,
              ),
            ],
          ],
        ),
      ),
    );
  }
}

/// Visual digit boxes with a full-size transparent TextField on top so taps
/// always reach the input and the keyboard can be re-shown after dismiss.
class _OtpCodeInput extends StatefulWidget {
  const _OtpCodeInput({
    required this.controller,
    required this.focusNode,
    required this.length,
    required this.hasError,
    required this.onChanged,
  });

  final TextEditingController controller;
  final FocusNode focusNode;
  final int length;
  final bool hasError;
  final ValueChanged<String> onChanged;

  @override
  State<_OtpCodeInput> createState() => _OtpCodeInputState();
}

class _OtpCodeInputState extends State<_OtpCodeInput> {
  @override
  void initState() {
    super.initState();
    widget.focusNode.addListener(_onFocusChanged);
    widget.controller.addListener(_onTextChanged);
  }

  @override
  void dispose() {
    widget.focusNode.removeListener(_onFocusChanged);
    widget.controller.removeListener(_onTextChanged);
    super.dispose();
  }

  void _onFocusChanged() => setState(() {});
  void _onTextChanged() => setState(() {});

  void _openKeyboard() {
    final node = widget.focusNode;
    if (node.hasFocus) {
      node.unfocus();
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (!mounted) return;
        node.requestFocus();
      });
      return;
    }
    node.requestFocus();
  }

  @override
  Widget build(BuildContext context) {
    final code = widget.controller.text;
    final length = widget.length;
    final focusNode = widget.focusNode;
    final hasError = widget.hasError;

    return Stack(
      alignment: Alignment.center,
      children: [
        Row(
          children: [
            for (var i = 0; i < length; i++) ...[
              Expanded(
                child: AspectRatio(
                  aspectRatio: 0.9,
                  child: AnimatedContainer(
                    duration: AppTheme.motionFast,
                    alignment: Alignment.center,
                    decoration: BoxDecoration(
                      color: AppTheme.surfaceLow,
                      borderRadius: BorderRadius.circular(AppTheme.radiusSm),
                      border: Border.all(
                        color: hasError
                            ? AppTheme.accentRed
                            : (focusNode.hasFocus &&
                                    i == code.length.clamp(0, length - 1))
                                ? AppTheme.cta
                                : AppTheme.neutral200,
                        width: 1.5,
                      ),
                    ),
                    child: Text(
                      i < code.length ? code[i] : '',
                      style: Theme.of(context).textTheme.titleLarge?.copyWith(
                            color: AppTheme.ink,
                            fontWeight: FontWeight.w700,
                          ),
                    ),
                  ),
                ),
              ),
              if (i < length - 1) const SizedBox(width: 8),
            ],
          ],
        ),
        Positioned.fill(
          child: TextField(
            controller: widget.controller,
            focusNode: focusNode,
            keyboardType: TextInputType.number,
            textInputAction: TextInputAction.done,
            autofillHints: const [AutofillHints.oneTimeCode],
            maxLength: length,
            autocorrect: false,
            enableSuggestions: false,
            inputFormatters: [
              FilteringTextInputFormatter.digitsOnly,
              LengthLimitingTextInputFormatter(length),
            ],
            onChanged: widget.onChanged,
            onTap: _openKeyboard,
            decoration: const InputDecoration(
              counterText: '',
              border: InputBorder.none,
              contentPadding: EdgeInsets.zero,
              isDense: true,
            ),
            style: const TextStyle(
              color: Colors.transparent,
              fontSize: 1,
              height: 1,
            ),
            cursorColor: Colors.transparent,
            showCursor: false,
            enableInteractiveSelection: false,
          ),
        ),
      ],
    );
  }
}

class _BottomConfirmBar extends StatelessWidget {
  const _BottomConfirmBar({
    required this.canPass,
    required this.canFail,
    required this.isLoading,
    required this.allChecked,
    required this.hasUnchecked,
    required this.reasonReady,
    required this.evidenceReady,
    required this.otpReady,
    required this.onConfirm,
    required this.onFail,
  });

  final bool canPass;
  final bool canFail;
  final bool isLoading;
  final bool allChecked;
  final bool hasUnchecked;
  final bool reasonReady;
  final bool evidenceReady;
  final bool otpReady;
  final VoidCallback onConfirm;
  final VoidCallback onFail;

  @override
  Widget build(BuildContext context) {
    final hint = allChecked
        ? (!otpReady
            ? 'Nhập OTP để ký đạt'
            : 'Sẵn sàng ký xác nhận xe đạt')
        : (!reasonReady
            ? 'Bỏ tick hạng mục lỗi và ghi lý do để ký không đạt'
            : (!evidenceReady
                ? 'Chụp ảnh bằng chứng cho từng hạng mục không đạt'
                : (!otpReady
                    ? 'Nhập OTP để ký biên bản không đạt'
                    : 'Sẵn sàng ký xe không đảm bảo an toàn')));

    return Material(
      elevation: 8,
      color: AppTheme.surface,
      child: SafeArea(
        top: false,
        child: Padding(
          padding: const EdgeInsets.fromLTRB(
            AppTheme.spaceMd,
            AppTheme.spaceMd,
            AppTheme.spaceMd,
            AppTheme.spaceMd,
          ),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Text(
                hint,
                textAlign: TextAlign.center,
                style: Theme.of(context).textTheme.bodySmall?.copyWith(
                      color: AppTheme.onSurfaceVariant,
                      fontWeight: FontWeight.w600,
                    ),
              ),
              const SizedBox(height: AppTheme.spaceSm),
              FilledButton.icon(
                onPressed: canPass && !isLoading ? onConfirm : null,
                style: FilledButton.styleFrom(
                  backgroundColor: AppTheme.cta,
                  foregroundColor: Colors.white,
                  disabledBackgroundColor: AppTheme.neutral200,
                  minimumSize: const Size.fromHeight(48),
                  shape: RoundedRectangleBorder(
                    borderRadius: BorderRadius.circular(AppTheme.radiusMd),
                  ),
                ),
                icon: isLoading && canPass
                    ? const SizedBox.square(
                        dimension: 18,
                        child: CircularProgressIndicator(
                          strokeWidth: 2,
                          color: Colors.white,
                        ),
                      )
                    : const Icon(Icons.verified_user_outlined),
                label: Text(
                  isLoading && canPass ? 'Đang xác nhận…' : 'Ký đạt (Pass)',
                  style: const TextStyle(fontWeight: FontWeight.w700),
                ),
              ),
              const SizedBox(height: AppTheme.spaceSm),
              OutlinedButton.icon(
                onPressed: canFail && !isLoading ? onFail : null,
                style: OutlinedButton.styleFrom(
                  foregroundColor: AppTheme.accentRed,
                  side: BorderSide(
                    color: canFail ? AppTheme.accentRed : AppTheme.neutral200,
                  ),
                  minimumSize: const Size.fromHeight(48),
                  shape: RoundedRectangleBorder(
                    borderRadius: BorderRadius.circular(AppTheme.radiusMd),
                  ),
                ),
                icon: const Icon(Icons.report_gmailerrorred_outlined),
                label: Text(
                  isLoading && canFail
                      ? 'Đang gửi…'
                      : 'Ký không đạt (Fail)',
                  style: const TextStyle(fontWeight: FontWeight.w700),
                ),
              ),
              if (hasUnchecked) ...[
                const SizedBox(height: 6),
                Text(
                  'Không có nút đổi xe / hủy chuyến — vận hành sẽ nhận thông báo và điều phối.',
                  textAlign: TextAlign.center,
                  style: Theme.of(context).textTheme.bodySmall?.copyWith(
                        color: AppTheme.onSurfaceVariant,
                        height: 1.3,
                      ),
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }
}
