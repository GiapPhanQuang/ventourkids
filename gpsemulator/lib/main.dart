import 'dart:async';
import 'dart:convert';

import 'package:crypto/crypto.dart';
import 'package:flutter/material.dart';
import 'package:flutter_dotenv/flutter_dotenv.dart';
import 'package:geolocator/geolocator.dart';
import 'package:mqtt_client/mqtt_client.dart';
import 'package:mqtt_client/mqtt_server_client.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:uuid/uuid.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  try {
    await dotenv.load(fileName: '.env.example');
  } catch (_) {
    // Optional local overrides; UI defaults still work without dotenv.
  }
  runApp(const GpsEmulatorApp());
}

class GpsEmulatorApp extends StatelessWidget {
  const GpsEmulatorApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'GPS Emulator',
      theme: ThemeData(
        colorScheme: ColorScheme.fromSeed(seedColor: Colors.teal),
        useMaterial3: true,
      ),
      home: const EmulatorScreen(),
    );
  }
}

class EmulatorScreen extends StatefulWidget {
  const EmulatorScreen({super.key});

  @override
  State<EmulatorScreen> createState() => _EmulatorScreenState();
}

class _EmulatorScreenState extends State<EmulatorScreen> {
  final _hostController = TextEditingController(text: '0.tcp.ap.ngrok.io');
  final _portController = TextEditingController(text: '28337');
  final _deviceCodeController = TextEditingController(text: 'VTK-GPS-03');
  final _credentialRefController = TextEditingController();
  final _secretKeyController = TextEditingController();
  final _mqttPasswordController = TextEditingController();

  MqttServerClient? _client;
  bool _isConnected = false;
  bool _isConnecting = false;
  bool _sending = false;

  bool _autoSendEnabled = false;
  Timer? _timer;
  int _sequenceNo = 1;

  Position? _currentPosition;
  String? _lastError;
  String? _lastTopic;

  String get _deviceCode => _deviceCodeController.text.trim();

  /// Registry uses lowercase: `device_` + deviceCode.toLowerCase().
  String get _mqttUsername => 'device_${_deviceCode.toLowerCase()}';

  String get _mqttClientId => 'client_${_deviceCode.toLowerCase()}';

  String get _telemetryTopic =>
      'ventourkids/v1/devices/$_mqttUsername/telemetry';

  @override
  void initState() {
    super.initState();
    _loadPrefs();
    _determinePosition().then((pos) {
      if (!mounted) return;
      setState(() => _currentPosition = pos);
    });
  }

  Future<void> _loadPrefs() async {
    final prefs = await SharedPreferences.getInstance();
    if (!mounted) return;
    setState(() {
      _hostController.text =
          prefs.getString('host') ?? dotenv.env['MQTT_HOST'] ?? '0.tcp.ap.ngrok.io';
      _portController.text =
          prefs.getString('port') ?? dotenv.env['MQTT_PORT'] ?? '28337';
      _deviceCodeController.text =
          prefs.getString('deviceCode') ?? dotenv.env['DEVICE_CODE'] ?? 'VTK-GPS-03';
      _credentialRefController.text =
          prefs.getString('credentialRef') ?? dotenv.env['CREDENTIAL_REF'] ?? '';
      _secretKeyController.text =
          prefs.getString('secretKey') ?? dotenv.env['SECRET_KEY'] ?? '';
      _mqttPasswordController.text =
          prefs.getString('mqttPassword') ?? dotenv.env['MQTT_PASSWORD'] ?? '';
    });
  }

  Future<void> _savePrefs() async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString('host', _hostController.text);
    await prefs.setString('port', _portController.text);
    await prefs.setString('deviceCode', _deviceCodeController.text);
    await prefs.setString('credentialRef', _credentialRefController.text);
    await prefs.setString('secretKey', _secretKeyController.text);
    await prefs.setString('mqttPassword', _mqttPasswordController.text);
  }

  Future<Position?> _determinePosition() async {
    final serviceEnabled = await Geolocator.isLocationServiceEnabled();
    if (!serviceEnabled) {
      return null;
    }

    var permission = await Geolocator.checkPermission();
    if (permission == LocationPermission.denied) {
      permission = await Geolocator.requestPermission();
      if (permission == LocationPermission.denied) {
        return null;
      }
    }

    if (permission == LocationPermission.deniedForever) {
      return null;
    }

    return Geolocator.getCurrentPosition(
      locationSettings: const LocationSettings(
        accuracy: LocationAccuracy.high,
      ),
    );
  }

  void _safeSetState(VoidCallback fn) {
    if (!mounted) return;
    setState(fn);
  }

  Future<void> _toggleConnect() async {
    if (_isConnected) {
      _timer?.cancel();
      _timer = null;
      _autoSendEnabled = false;
      _client?.disconnect();
      return;
    }

    final deviceCode = _deviceCode;
    final credentialRef = _credentialRefController.text.trim();
    final secretKey = _secretKeyController.text.trim();
    final mqttPassword = _mqttPasswordController.text.trim();

    if (deviceCode.isEmpty) {
      _showSnack('Device Code bắt buộc');
      return;
    }
    if (credentialRef.isEmpty) {
      _showSnack('credentialRef bắt buộc (từ lúc issue device)');
      return;
    }
    if (secretKey.isEmpty) {
      _showSnack('Secret Key bắt buộc (paste as-is từ provisioning)');
      return;
    }
    if (mqttPassword.isEmpty) {
      _showSnack('MQTT Password bắt buộc (từ lúc issue device / dynsec)');
      return;
    }

    await _savePrefs();

    _safeSetState(() {
      _isConnecting = true;
      _lastError = null;
    });

    final host = _hostController.text.trim();
    final port = int.tryParse(_portController.text.trim()) ?? 1883;
    final username = _mqttUsername;
    final clientId = _mqttClientId;

    final client = MqttServerClient(host, clientId);
    client.port = port;
    client.logging(on: false);
    client.keepAlivePeriod = 60;
    client.autoReconnect = false;
    client.onDisconnected = () {
      _timer?.cancel();
      _timer = null;
      _safeSetState(() {
        _isConnected = false;
        _autoSendEnabled = false;
        _client = null;
      });
      debugPrint('MQTT Disconnected');
    };

    client.connectionMessage = MqttConnectMessage()
        .withClientIdentifier(clientId)
        .authenticateAs(username, mqttPassword)
        .startClean()
        .withWillQos(MqttQos.atLeastOnce);

    _client = client;

    try {
      await client.connect();
      final status = client.connectionStatus?.state;
      if (status != MqttConnectionState.connected) {
        throw StateError('MQTT state=$status');
      }
      _safeSetState(() {
        _isConnected = true;
        _lastTopic = _telemetryTopic;
      });
      debugPrint('MQTT Connected as $username → $_telemetryTopic');
    } catch (e) {
      debugPrint('MQTT Connect failed: $e');
      client.disconnect();
      _client = null;
      _safeSetState(() => _lastError = e.toString());
      _showSnack('Lỗi kết nối: $e');
    } finally {
      _safeSetState(() => _isConnecting = false);
    }
  }

  String _canonicalDecimal(double? value) {
    if (value == null) return '';
    // Match Java BigDecimal.stripTrailingZeros().toPlainString() for normal GPS ranges.
    var s = value.toString();
    if (s.contains('e') || s.contains('E')) {
      s = value.toStringAsFixed(12);
    }
    if (s.contains('.')) {
      s = s.replaceAll(RegExp(r'0*$'), '').replaceAll(RegExp(r'\.$'), '');
    }
    return s;
  }

  String _encoded(String? value) {
    if (value == null || value.trim().isEmpty) return '';
    return base64UrlEncode(utf8.encode(value.trim())).replaceAll('=', '');
  }

  /// ISO-8601 with millis only so Jackson Instant.toEpochMilli() matches HMAC input.
  String _recordedAtIso(int epochMillis) {
    return DateTime.fromMillisecondsSinceEpoch(epochMillis, isUtc: true)
        .toIso8601String();
  }

  Future<void> _sendTelemetry({bool isAuto = false}) async {
    if (!_isConnected || _client == null || _sending) return;

    final credentialRef = _credentialRefController.text.trim();
    final secretKey = _secretKeyController.text.trim();
    final deviceCode = _deviceCode;

    if (credentialRef.isEmpty || secretKey.isEmpty || deviceCode.isEmpty) {
      _showSnack('Thiếu deviceCode / credentialRef / secret');
      return;
    }

    _sending = true;
    try {
      final pos = await _determinePosition();
      if (!mounted) return;
      if (pos != null) {
        setState(() => _currentPosition = pos);
      }

      // POSITION requires lat/lon — do not publish incomplete payloads.
      if (pos == null) {
        _safeSetState(() => _lastError = 'GPS null — bỏ qua gửi POSITION');
        if (!isAuto) {
          _showSnack('Chưa có GPS. Bật Location rồi thử lại.');
        }
        return;
      }

      final lat = pos.latitude;
      final lon = pos.longitude;
      final accuracy = pos.accuracy;

      final nonce = const Uuid().v4().replaceAll('-', '');
      final epochMillis = DateTime.now().toUtc().millisecondsSinceEpoch;
      final recordedAtIso = _recordedAtIso(epochMillis);

      const batteryLevel = 80;
      const signalQuality = 25;
      const sourceType = 'GPS';
      const eventType = 'POSITION';
      const firmwareVersion = 'flutter-emulator-1.0.0';
      const bufferedFlag = '0';

      final canonicalPayload = [
        'v2',
        _encoded(deviceCode),
        _encoded(credentialRef),
        '', // bootId
        '', // eventId
        _encoded(nonce),
        eventType.toUpperCase(),
        _canonicalDecimal(lat),
        _canonicalDecimal(lon),
        _canonicalDecimal(accuracy),
        sourceType.toUpperCase(),
        '', // headingDegrees
        '', // altitudeMeters
        batteryLevel.toString(),
        signalQuality.toString(),
        _encoded(firmwareVersion),
        bufferedFlag,
        epochMillis.toString(),
      ].join('|');

      // Secret is the UTF-8 string from issue (Base64-looking chars, not decoded bytes).
      final hmac = Hmac(sha256, utf8.encode(secretKey));
      final digest = hmac.convert(utf8.encode(canonicalPayload));
      final signature = base64UrlEncode(digest.bytes).replaceAll('=', '');

      final payloadMap = <String, Object?>{
        'deviceCode': deviceCode,
        'credentialRef': credentialRef,
        'protocolVersion': 2,
        'eventType': eventType,
        'sourceType': sourceType,
        'batteryLevel': batteryLevel,
        'signalQuality': signalQuality,
        'sequenceNo': _sequenceNo,
        'firmwareVersion': firmwareVersion,
        'buffered': false,
        'latitude': lat,
        'longitude': lon,
        'accuracyMeters': accuracy,
        'recordedAt': recordedAtIso,
        'nonce': nonce,
        'signature': signature,
      };

      final payloadStr = jsonEncode(payloadMap);
      debugPrint('Canonical: $canonicalPayload');
      debugPrint('Sending payload: $payloadStr');

      final builder = MqttClientPayloadBuilder();
      builder.addString(payloadStr);

      final topic = _telemetryTopic;
      _client!.publishMessage(topic, MqttQos.atLeastOnce, builder.payload!);

      _safeSetState(() {
        _sequenceNo++;
        _lastTopic = topic;
        _lastError = null;
      });

      if (!isAuto) {
        _showSnack('Đã gửi telemetry ($topic)', duration: const Duration(seconds: 1));
      }
    } catch (e) {
      debugPrint('Send failed: $e');
      _safeSetState(() => _lastError = e.toString());
      if (!isAuto) {
        _showSnack('Gửi thất bại: $e');
      }
    } finally {
      _sending = false;
    }
  }

  void _toggleAutoSend(bool? value) {
    final enable = value ?? false;
    _timer?.cancel();
    _timer = null;
    _safeSetState(() => _autoSendEnabled = enable);

    if (!enable || !_isConnected) return;

    // Fire-and-forget first tick; periodic waits for prior send via _sending guard.
    unawaited(_sendTelemetry(isAuto: true));
    _timer = Timer.periodic(const Duration(seconds: 5), (_) {
      unawaited(_sendTelemetry(isAuto: true));
    });
  }

  void _showSnack(String message, {Duration duration = const Duration(seconds: 3)}) {
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(content: Text(message), duration: duration),
    );
  }

  @override
  void dispose() {
    _timer?.cancel();
    _client?.disconnect();
    _hostController.dispose();
    _portController.dispose();
    _deviceCodeController.dispose();
    _credentialRefController.dispose();
    _secretKeyController.dispose();
    _mqttPasswordController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final fieldsEnabled = !_isConnected && !_isConnecting;

    return Scaffold(
      appBar: AppBar(
        title: const Text('VTK GPS Emulator'),
        backgroundColor: Theme.of(context).colorScheme.inversePrimary,
      ),
      body: SingleChildScrollView(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            const Text(
              'App đọc GPS điện thoại thật (không fake lộ trình). '
              'Paste credential từ DeviceRegistry issue/reveal.',
              style: TextStyle(fontSize: 13, color: Colors.black54),
            ),
            const SizedBox(height: 12),
            Row(
              children: [
                Expanded(
                  flex: 3,
                  child: TextField(
                    controller: _hostController,
                    decoration: const InputDecoration(
                      labelText: 'MQTT Host',
                      border: OutlineInputBorder(),
                    ),
                    enabled: fieldsEnabled,
                  ),
                ),
                const SizedBox(width: 8),
                Expanded(
                  flex: 1,
                  child: TextField(
                    controller: _portController,
                    decoration: const InputDecoration(
                      labelText: 'Port',
                      border: OutlineInputBorder(),
                    ),
                    keyboardType: TextInputType.number,
                    enabled: fieldsEnabled,
                  ),
                ),
              ],
            ),
            const SizedBox(height: 12),
            TextField(
              controller: _deviceCodeController,
              decoration: InputDecoration(
                labelText: 'Device Code',
                helperText: 'MQTT user/topic: $_mqttUsername',
                border: const OutlineInputBorder(),
              ),
              enabled: fieldsEnabled,
              onChanged: (_) => setState(() {}),
            ),
            const SizedBox(height: 12),
            TextField(
              controller: _credentialRefController,
              decoration: const InputDecoration(
                labelText: 'credentialRef (bắt buộc v2)',
                helperText: 'VD: CR-abcd1234 từ lúc issue device',
                border: OutlineInputBorder(),
              ),
              enabled: fieldsEnabled,
            ),
            const SizedBox(height: 12),
            TextField(
              controller: _secretKeyController,
              decoration: const InputDecoration(
                labelText: 'Secret Key (paste as-is)',
                helperText:
                    'Chuỗi UTF-8 từ provisioning — không decode Base64 trước khi paste',
                border: OutlineInputBorder(),
              ),
              enabled: fieldsEnabled,
              obscureText: true,
            ),
            const SizedBox(height: 12),
            TextField(
              controller: _mqttPasswordController,
              decoration: const InputDecoration(
                labelText: 'MQTT Password',
                helperText: 'mqttPassword từ issue/reveal (dynsec)',
                border: OutlineInputBorder(),
              ),
              enabled: fieldsEnabled,
              obscureText: true,
            ),
            const SizedBox(height: 16),
            ElevatedButton(
              onPressed: _isConnecting ? null : _toggleConnect,
              style: ElevatedButton.styleFrom(
                backgroundColor:
                    _isConnected ? Colors.red.shade100 : Colors.teal.shade100,
                padding: const EdgeInsets.symmetric(vertical: 16),
              ),
              child: _isConnecting
                  ? const SizedBox(
                      height: 22,
                      width: 22,
                      child: CircularProgressIndicator(strokeWidth: 2),
                    )
                  : Text(_isConnected ? 'NGẮT KẾT NỐI' : 'KẾT NỐI'),
            ),
            const Divider(height: 32),
            Text(
              'Trạng thái: ${_isConnected ? 'Đã kết nối' : 'Chưa kết nối'}'
              '${_sending ? ' · đang gửi…' : ''}',
              style: TextStyle(
                fontWeight: FontWeight.bold,
                color: _isConnected ? Colors.green : Colors.red,
              ),
            ),
            const SizedBox(height: 8),
            Text(
              'Topic: ${_lastTopic ?? _telemetryTopic}',
              style: const TextStyle(fontSize: 12, fontFamily: 'monospace'),
            ),
            const SizedBox(height: 8),
            Text(
              'Toạ độ GPS: ${_currentPosition != null ? '${_currentPosition!.latitude}, ${_currentPosition!.longitude}' : 'Chưa có — bật Location'}',
            ),
            if (_lastError != null) ...[
              const SizedBox(height: 8),
              Text(
                _lastError!,
                style: TextStyle(color: Colors.red.shade700, fontSize: 12),
              ),
            ],
            const SizedBox(height: 16),
            ElevatedButton.icon(
              onPressed: _isConnected && !_sending
                  ? () => unawaited(_sendTelemetry(isAuto: false))
                  : null,
              icon: const Icon(Icons.send),
              label: const Text('GỬI TOẠ ĐỘ NGAY'),
              style: ElevatedButton.styleFrom(
                padding: const EdgeInsets.symmetric(vertical: 16),
              ),
            ),
            const SizedBox(height: 16),
            CheckboxListTile(
              title: const Text('Gửi tự động mỗi 5 giây'),
              value: _autoSendEnabled,
              onChanged: _isConnected ? _toggleAutoSend : null,
              tileColor: Colors.grey.shade100,
              shape: RoundedRectangleBorder(
                borderRadius: BorderRadius.circular(8),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
