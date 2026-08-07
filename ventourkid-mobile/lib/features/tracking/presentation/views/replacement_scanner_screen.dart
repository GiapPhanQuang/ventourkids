import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:mobile_scanner/mobile_scanner.dart';

import '../../../../core/network/api_exception.dart';
import '../../../../shared/widgets/app_back_leading.dart';
import '../../providers.dart';

class ReplacementScannerScreen extends ConsumerStatefulWidget {
  const ReplacementScannerScreen({super.key, required this.assignmentId});

  final String assignmentId;

  @override
  ConsumerState<ReplacementScannerScreen> createState() =>
      _ReplacementScannerScreenState();
}

class _ReplacementScannerScreenState
    extends ConsumerState<ReplacementScannerScreen> {
  final _scanner = MobileScannerController(
    formats: const [BarcodeFormat.qrCode],
  );
  final _reasonController = TextEditingController();
  String? _qrPayload;
  Map<String, dynamic>? _preview;
  String? _error;
  bool _busy = false;

  @override
  void dispose() {
    _scanner.dispose();
    _reasonController.dispose();
    super.dispose();
  }

  Future<void> _detected(BarcodeCapture capture) async {
    if (_busy || _qrPayload != null) return;
    final value = capture.barcodes.isEmpty
        ? null
        : capture.barcodes.first.rawValue;
    if (value == null || value.isEmpty) return;
    await _scanner.stop();
    setState(() {
      _busy = true;
      _error = null;
      _qrPayload = value;
    });
    try {
      final preview = await ref
          .read(trackingRemoteDataSourceProvider)
          .previewReplacement(widget.assignmentId, value);
      if (mounted) {
        setState(() {
          _preview = preview;
          _busy = false;
        });
      }
    } catch (error) {
      if (mounted) {
        setState(() {
          _error = ApiException.userMessage(
            error,
            fallback: 'Không đọc được QR thiết bị. Vui lòng thử lại.',
          );
          _busy = false;
        });
      }
    }
  }

  Future<void> _scanAgain() async {
    setState(() {
      _qrPayload = null;
      _preview = null;
      _error = null;
    });
    await _scanner.start();
  }

  Future<void> _confirm() async {
    final payload = _qrPayload;
    final reason = _reasonController.text.trim();
    if (payload == null || _preview == null || reason.isEmpty) return;
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      await ref
          .read(trackingRemoteDataSourceProvider)
          .replaceDevice(widget.assignmentId, payload, reason);
      if (mounted) Navigator.of(context).pop(true);
    } catch (error) {
      final status = ApiException.maybeFrom(error)?.statusCode;
      if (status == null || status >= 500) {
        await ref
            .read(trackingOfflineOutboxProvider)
            .enqueueTrackerReplacement(
              assignmentId: widget.assignmentId,
              newDeviceQrPayload: payload,
              reason: reason,
            );
        if (mounted) Navigator.of(context).pop(true);
        return;
      }
      if (mounted) {
        setState(() {
          _error = ApiException.userMessage(
            error,
            fallback: 'Không thay được thiết bị. Vui lòng thử lại.',
          );
          _busy = false;
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        leading: buildAppBackLeading(context),
        title: const Text('Thay thiết bị GPS'),
      ),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          ClipRRect(
            borderRadius: BorderRadius.circular(8),
            child: SizedBox(
              height: 280,
              child: Stack(
                fit: StackFit.expand,
                children: [
                  MobileScanner(controller: _scanner, onDetect: _detected),
                  Center(
                    child: Container(
                      width: 210,
                      height: 210,
                      decoration: BoxDecoration(
                        border: Border.all(color: Colors.white, width: 3),
                        borderRadius: BorderRadius.circular(8),
                      ),
                    ),
                  ),
                ],
              ),
            ),
          ),
          if (_busy)
            const Padding(
              padding: EdgeInsets.only(top: 12),
              child: LinearProgressIndicator(),
            ),
          if (_error != null)
            Padding(
              padding: const EdgeInsets.only(top: 12),
              child: MaterialBanner(
                content: Text(_error!),
                actions: [
                  TextButton(
                    onPressed: _scanAgain,
                    child: const Text('Quét lại'),
                  ),
                ],
              ),
            ),
          if (_preview != null) ...[
            const SizedBox(height: 16),
            Card(
              margin: EdgeInsets.zero,
              shape: RoundedRectangleBorder(
                borderRadius: BorderRadius.circular(8),
                side: BorderSide(color: Theme.of(context).dividerColor),
              ),
              child: Padding(
                padding: const EdgeInsets.all(16),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    const Text(
                      'Xác nhận thiết bị',
                      style: TextStyle(fontWeight: FontWeight.w700),
                    ),
                    const SizedBox(height: 10),
                    Text('Thiết bị cũ: ${_preview!['oldDeviceCode']}'),
                    Text('Thiết bị mới: ${_preview!['newDeviceCode']}'),
                    Text('Đối tượng: ${_preview!['targetType']}'),
                    Text('Xe: ${_preview!['operationVehicleId'] ?? '-'}'),
                  ],
                ),
              ),
            ),
            const SizedBox(height: 16),
            TextField(
              controller: _reasonController,
              maxLength: 500,
              minLines: 2,
              maxLines: 4,
              onChanged: (_) => setState(() {}),
              decoration: const InputDecoration(
                labelText: 'Lý do thay thiết bị',
                border: OutlineInputBorder(),
              ),
            ),
            const SizedBox(height: 8),
            FilledButton.icon(
              onPressed: _busy || _reasonController.text.trim().isEmpty
                  ? null
                  : _confirm,
              icon: const Icon(Icons.swap_horiz),
              label: const Text('Xác nhận thay thiết bị'),
            ),
            TextButton.icon(
              onPressed: _busy ? null : _scanAgain,
              icon: const Icon(Icons.qr_code_scanner),
              label: const Text('Quét mã khác'),
            ),
          ],
        ],
      ),
    );
  }
}
