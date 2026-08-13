import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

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
    await dotenv.load(fileName: '.env');
  } catch (_) {
    // Optional local overrides; UI defaults still work without dotenv.
  }
  runApp(const GpsEmulatorApp());
}

class _LogEntry {
  const _LogEntry({
    required this.message,
    required this.timestamp,
    this.isError = false,
    this.isSuccess = false,
  });

  final String message;
  final DateTime timestamp;
  final bool isError;
  final bool isSuccess;
}

class _VirtualGpsDeviceConfig {
  const _VirtualGpsDeviceConfig({
    required this.deviceCode,
    required this.clientId,
    required this.username,
    required this.topic,
    required this.credentialRef,
    required this.secretKey,
    required this.password,
    this.delaySeconds = 0,
  });

  final String deviceCode;
  final String clientId;
  final String username;
  final String topic;
  final String credentialRef;
  final String secretKey;
  final String password;
  final int delaySeconds;

  factory _VirtualGpsDeviceConfig.fromJson(Map<String, dynamic> json) {
    return _VirtualGpsDeviceConfig(
      deviceCode: (json['deviceCode'] as String? ?? '').trim(),
      clientId: (json['clientId'] as String? ?? '').trim(),
      username: (json['username'] as String? ?? '').trim(),
      topic: (json['topic'] as String? ?? '').trim(),
      credentialRef: (json['credentialRef'] as String? ?? '').trim(),
      secretKey: (json['secretKey'] as String? ?? '').trim(),
      password: (json['password'] as String? ?? '').trim(),
      delaySeconds: (json['delaySeconds'] as num? ?? 0).toInt().clamp(0, 600),
    );
  }

  Map<String, dynamic> toJson() => {
        'deviceCode': deviceCode,
        'clientId': clientId,
        'username': username,
        'topic': topic,
        'credentialRef': credentialRef,
        'secretKey': secretKey,
        'password': password,
        'delaySeconds': delaySeconds,
      };

  bool get isConfigured => [
        deviceCode,
        clientId,
        username,
        topic,
        credentialRef,
        secretKey,
        password,
      ].every((value) => value.isNotEmpty);
}

class _PositionSample {
  const _PositionSample({
    required this.latitude,
    required this.longitude,
    required this.accuracy,
    required this.capturedAt,
  });

  final double latitude;
  final double longitude;
  final double accuracy;
  final DateTime capturedAt;
}

class GpsEmulatorApp extends StatelessWidget {
  const GpsEmulatorApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'GPS Emulator',
      debugShowCheckedModeBanner: false,
      theme: ThemeData(
        brightness: Brightness.dark,
        scaffoldBackgroundColor: const Color(0xFF0B0F19),
        colorScheme: const ColorScheme.dark(
          primary: Color(0xFF3B82F6),
          secondary: Color(0xFF10B981),
          surface: Color(0xFF1E293B),
        ),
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
  static const _panelColor = Color(0xFF1E293B);
  static const _surfaceColor = Color(0xFF0F172A);
  static const _mutedColor = Color(0xFF94A3B8);

  final _hostController = TextEditingController(text: '0.tcp.ap.ngrok.io');
  final _portController = TextEditingController(text: '28337');
  final _deviceCodeController = TextEditingController(text: 'VTK-GPS-03');
  final _mqttClientIdController = TextEditingController();
  final _mqttUsernameController = TextEditingController();
  final _mqttTopicController = TextEditingController();
  final _credentialRefController = TextEditingController();
  final _secretKeyController = TextEditingController();
  final _mqttPasswordController = TextEditingController();
  MqttServerClient? _client;
  final Map<String, MqttServerClient> _deviceClients = {};
  List<_VirtualGpsDeviceConfig> _runtimeDevices = const [];
  List<_VirtualGpsDeviceConfig> _configuredDevices = const [];
  Set<String> _selectedDeviceCodes = <String>{};
  bool _isConnected = false;
  bool _isConnecting = false;
  bool _sending = false;
  bool _mqttTlsEnabled = false;
  String _mqttCaPem = '';

  bool _autoSendEnabled = false;
  Timer? _timer;
  int _sequenceNo = 1;

  Position? _currentPosition;
  String? _lastError;
  String? _lastTopic;
  final List<_LogEntry> _logs = [];
  final List<_PositionSample> _positionHistory = [];
  final ScrollController _logScrollController = ScrollController();

  String get _deviceCode => _deviceCodeController.text.trim();

  String get _mqttUsername => _mqttUsernameController.text.trim();

  String get _mqttClientId => _mqttClientIdController.text.trim();

  String get _telemetryTopic => _mqttTopicController.text.trim();

  _VirtualGpsDeviceConfig get _primaryDevice => _VirtualGpsDeviceConfig(
        deviceCode: _deviceCode,
        clientId: _mqttClientId,
        username: _mqttUsername,
        topic: _telemetryTopic,
        credentialRef: _credentialRefController.text.trim(),
        secretKey: _secretKeyController.text.trim(),
        password: _mqttPasswordController.text.trim(),
      );

  List<_VirtualGpsDeviceConfig> _readConfiguredDevices() {
    final devices = <_VirtualGpsDeviceConfig>[_primaryDevice];
    final indexes = dotenv.env.keys
        .map((key) => RegExp(r'^DEVICE_(\d+)_CODE$').firstMatch(key))
        .whereType<RegExpMatch>()
        .map((match) => int.parse(match.group(1)!))
        .toSet()
        .toList()
      ..sort();

    for (final index in indexes) {
      final suffix = '_$index';
      devices.add(_VirtualGpsDeviceConfig(
        deviceCode: dotenv.env['DEVICE${suffix}_CODE']?.trim() ?? '',
        clientId: dotenv.env['MQTT${suffix}_CLIENT_ID']?.trim() ?? '',
        username: dotenv.env['MQTT${suffix}_USERNAME']?.trim() ?? '',
        topic: dotenv.env['MQTT${suffix}_TOPIC']?.trim() ?? '',
        credentialRef: dotenv.env['CREDENTIAL${suffix}_REF']?.trim() ?? '',
        secretKey: dotenv.env['SECRET${suffix}_KEY']?.trim() ?? '',
        password: dotenv.env['MQTT${suffix}_PASSWORD']?.trim() ?? '',
        delaySeconds: (int.tryParse(dotenv.env['DEVICE${suffix}_DELAY_SECONDS'] ?? '') ?? 0)
            .clamp(0, 600)
            .toInt(),
      ));
    }
    devices.addAll(_runtimeDevices);
    final uniqueDevices = <String, _VirtualGpsDeviceConfig>{};
    for (final device in devices) {
      if (device.deviceCode.isNotEmpty) {
        uniqueDevices.putIfAbsent(device.deviceCode, () => device);
      }
    }
    return uniqueDevices.values.toList();
  }

  List<_VirtualGpsDeviceConfig> _readRuntimeDevices(SharedPreferences prefs) {
    final raw = prefs.getString('runtimeDeviceProfiles');
    if (raw == null || raw.isEmpty) return const [];
    try {
      final decoded = jsonDecode(raw) as List<dynamic>;
      return decoded
          .whereType<Map<String, dynamic>>()
          .map(_VirtualGpsDeviceConfig.fromJson)
          .where((device) => device.deviceCode.isNotEmpty)
          .toList();
    } catch (_) {
      _addLog('Saved device profiles are invalid and were ignored.', isError: true);
      return const [];
    }
  }

  Future<void> _saveRuntimeDevices() async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString(
      'runtimeDeviceProfiles',
      jsonEncode(_runtimeDevices.map((device) => device.toJson()).toList()),
    );
  }

  List<_VirtualGpsDeviceConfig> get _selectedDevices => _configuredDevices
      .where((device) => _selectedDeviceCodes.contains(device.deviceCode))
      .toList();

  String get _selectedTopics =>
      _selectedDevices.map((device) => device.topic).where((topic) => topic.isNotEmpty).join('\n');

  void _addLog(String message, {bool isError = false, bool isSuccess = false}) {
    if (!mounted) return;
    setState(() {
      _logs.add(
        _LogEntry(
          message: message,
          timestamp: DateTime.now(),
          isError: isError,
          isSuccess: isSuccess,
        ),
      );
      if (_logs.length > 200) _logs.removeAt(0);
    });
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (_logScrollController.hasClients) {
        _logScrollController.animateTo(
          _logScrollController.position.maxScrollExtent,
          duration: const Duration(milliseconds: 250),
          curve: Curves.easeOut,
        );
      }
    });
  }

  @override
  void initState() {
    super.initState();
    _addLog('Starting GPS emulator. Loading local configuration...');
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
      _mqttTlsEnabled = prefs.getBool('mqttTlsEnabled') ??
          (dotenv.env['MQTT_TLS_ENABLED']?.trim().toLowerCase() == 'true' ||
              _portController.text.trim() == '8883');
      _mqttCaPem = prefs.getString('mqttCaPem') ?? '';
      _deviceCodeController.text =
          prefs.getString('deviceCode') ?? dotenv.env['DEVICE_CODE'] ?? 'VTK-GPS-03';
      _mqttClientIdController.text =
          prefs.getString('mqttClientId') ?? dotenv.env['MQTT_CLIENT_ID'] ?? '';
      _mqttUsernameController.text =
          prefs.getString('mqttUsername') ?? dotenv.env['MQTT_USERNAME'] ?? '';
      _mqttTopicController.text =
          prefs.getString('mqttTopic') ?? dotenv.env['MQTT_TOPIC'] ?? '';
      _credentialRefController.text =
          prefs.getString('credentialRef') ?? dotenv.env['CREDENTIAL_REF'] ?? '';
      _secretKeyController.text =
          prefs.getString('secretKey') ?? dotenv.env['SECRET_KEY'] ?? '';
      _mqttPasswordController.text =
          prefs.getString('mqttPassword') ?? dotenv.env['MQTT_PASSWORD'] ?? '';
      _runtimeDevices = _readRuntimeDevices(prefs);
      // Device profiles are intentionally sourced from .env. This prevents a
      // stale SharedPreferences value from changing the selected issued device.
      _deviceCodeController.text = dotenv.env['DEVICE_CODE']?.trim().isNotEmpty == true
          ? dotenv.env['DEVICE_CODE']!.trim()
          : _deviceCodeController.text;
      _mqttClientIdController.text = dotenv.env['MQTT_CLIENT_ID']?.trim().isNotEmpty == true
          ? dotenv.env['MQTT_CLIENT_ID']!.trim()
          : _mqttClientIdController.text;
      _mqttUsernameController.text = dotenv.env['MQTT_USERNAME']?.trim().isNotEmpty == true
          ? dotenv.env['MQTT_USERNAME']!.trim()
          : _mqttUsernameController.text;
      _mqttTopicController.text = dotenv.env['MQTT_TOPIC']?.trim().isNotEmpty == true
          ? dotenv.env['MQTT_TOPIC']!.trim()
          : _mqttTopicController.text;
      _credentialRefController.text = dotenv.env['CREDENTIAL_REF']?.trim().isNotEmpty == true
          ? dotenv.env['CREDENTIAL_REF']!.trim()
          : _credentialRefController.text;
      _secretKeyController.text = dotenv.env['SECRET_KEY']?.trim().isNotEmpty == true
          ? dotenv.env['SECRET_KEY']!.trim()
          : _secretKeyController.text;
      _mqttPasswordController.text = dotenv.env['MQTT_PASSWORD']?.trim().isNotEmpty == true
          ? dotenv.env['MQTT_PASSWORD']!.trim()
          : _mqttPasswordController.text;
      _configuredDevices = _readConfiguredDevices();
      final savedCodes = prefs.getStringList('selectedDeviceCodes') ?? const <String>[];
      _selectedDeviceCodes = savedCodes
          .where((code) => _configuredDevices.any((device) => device.deviceCode == code))
          .toSet();
      if (_selectedDeviceCodes.isEmpty && _configuredDevices.isNotEmpty) {
        _selectedDeviceCodes = {_configuredDevices.first.deviceCode};
      }
    });
    _addLog(
      'Configuration loaded for device ${_deviceCode.isEmpty ? "(not set)" : _deviceCode}.',
      isSuccess: true,
    );
  }

  Future<void> _savePrefs() async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString('host', _hostController.text);
    await prefs.setString('port', _portController.text);
    await prefs.setBool('mqttTlsEnabled', _mqttTlsEnabled);
    await prefs.setString('mqttCaPem', _mqttCaPem);
    await prefs.setString('deviceCode', _deviceCodeController.text);
    await prefs.setString('mqttClientId', _mqttClientIdController.text);
    await prefs.setString('mqttUsername', _mqttUsernameController.text);
    await prefs.setString('mqttTopic', _mqttTopicController.text);
    await prefs.setString('credentialRef', _credentialRefController.text);
    await prefs.setString('secretKey', _secretKeyController.text);
    await prefs.setString('mqttPassword', _mqttPasswordController.text);
    await prefs.setStringList('selectedDeviceCodes', _selectedDeviceCodes.toList());
    await _saveRuntimeDevices();
  }

  Future<void> _configureTls(MqttServerClient client) async {
    if (!_mqttTlsEnabled) return;
    if (_mqttCaPem.trim().isEmpty) {
      throw StateError('TLS is enabled but the MQTT CA certificate has not been configured.');
    }
    final context = SecurityContext(withTrustedRoots: false);
    context.setTrustedCertificatesBytes(Uint8List.fromList(utf8.encode(_mqttCaPem)));
    client.secure = true;
    client.securityContext = context;
    // Do not set onBadCertificate: invalid chain, expired certificate or
    // hostname mismatch must fail the connection instead of being accepted.
  }

  Future<void> _showCaCertificateDialog() async {
    final controller = TextEditingController(text: _mqttCaPem);
    final certificate = await showDialog<String>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('MQTT CA certificate'),
        content: SizedBox(
          width: 520,
          child: TextField(
            controller: controller,
            minLines: 8,
            maxLines: 14,
            autocorrect: false,
            enableSuggestions: false,
            decoration: const InputDecoration(
              border: OutlineInputBorder(),
              alignLabelWithHint: true,
              hintText: '-----BEGIN CERTIFICATE-----\n...\n-----END CERTIFICATE-----',
              helperText: 'Paste ca.crt only. Never paste ca.key or a server private key.',
            ),
          ),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context),
            child: const Text('Cancel'),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(context, controller.text.trim()),
            child: const Text('Save CA'),
          ),
        ],
      ),
    );
    if (certificate == null) return;

    try {
      final context = SecurityContext(withTrustedRoots: false);
      context.setTrustedCertificatesBytes(Uint8List.fromList(utf8.encode(certificate)));
    } catch (_) {
      _showSnack('CA certificate is invalid. Paste the public ca.crt PEM file.');
      return;
    }
    _safeSetState(() => _mqttCaPem = certificate);
    await _savePrefs();
    _addLog('MQTT CA certificate saved on this device.', isSuccess: true);
  }

  Future<void> _showDeviceProfileDialog({_VirtualGpsDeviceConfig? existing}) async {
    final originalDeviceCode = existing?.deviceCode;
    final deviceCode = TextEditingController(text: existing?.deviceCode ?? '');
    final clientId = TextEditingController(text: existing?.clientId ?? '');
    final username = TextEditingController(text: existing?.username ?? '');
    final topic = TextEditingController(text: existing?.topic ?? '');
    final credentialRef = TextEditingController(text: existing?.credentialRef ?? '');
    final secretKey = TextEditingController(text: existing?.secretKey ?? '');
    final password = TextEditingController(text: existing?.password ?? '');
    final delay = TextEditingController(text: (existing?.delaySeconds ?? 0).toString());

    final saved = await showDialog<_VirtualGpsDeviceConfig>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text(existing == null ? 'Thêm thiết bị GPS' : 'Sửa thiết bị GPS'),
        content: SizedBox(
          width: 420,
          child: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                _profileField(deviceCode, 'Device Code'),
                _profileField(clientId, 'MQTT Client ID'),
                _profileField(username, 'MQTT Username'),
                _profileField(topic, 'MQTT Topic'),
                _profileField(credentialRef, 'credentialRef'),
                _profileField(secretKey, 'Secret Key', obscure: true),
                _profileField(password, 'MQTT Password', obscure: true),
                _profileField(delay, 'Độ trễ (giây)', number: true),
              ],
            ),
          ),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context), child: const Text('Hủy')),
          FilledButton(
            onPressed: () {
              if (deviceCode.text.trim().isEmpty) return;
              Navigator.pop(context, _VirtualGpsDeviceConfig(
                deviceCode: deviceCode.text.trim(), clientId: clientId.text.trim(),
                username: username.text.trim(), topic: topic.text.trim(),
                credentialRef: credentialRef.text.trim(), secretKey: secretKey.text.trim(),
                password: password.text.trim(),
                delaySeconds: (int.tryParse(delay.text.trim()) ?? 0).clamp(0, 600).toInt(),
              ));
            },
            child: const Text('Lưu thiết bị'),
          ),
        ],
      ),
    );
    if (saved == null || !mounted) return;
    setState(() {
      _runtimeDevices = [
        ..._runtimeDevices.where((device) =>
            device.deviceCode != saved.deviceCode &&
            device.deviceCode != originalDeviceCode),
        saved,
      ];
      _configuredDevices = _readConfiguredDevices();
      _selectedDeviceCodes.add(saved.deviceCode);
    });
    await _savePrefs();
    _addLog('Saved runtime GPS device profile: ${saved.deviceCode}.', isSuccess: true);
  }

  Widget _profileField(TextEditingController controller, String label, {bool obscure = false, bool number = false}) {
    return Padding(
      padding: const EdgeInsets.only(bottom: 8),
      child: TextField(
        controller: controller,
        obscureText: obscure,
        keyboardType: number ? TextInputType.number : TextInputType.text,
        decoration: InputDecoration(labelText: label, border: const OutlineInputBorder()),
      ),
    );
  }

  Future<void> _deleteRuntimeDevice(String deviceCode) async {
    setState(() {
      _runtimeDevices = _runtimeDevices.where((device) => device.deviceCode != deviceCode).toList();
      _configuredDevices = _readConfiguredDevices();
      _selectedDeviceCodes.remove(deviceCode);
    });
    await _savePrefs();
    _addLog('Removed runtime GPS device profile: $deviceCode.');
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

  Future<void> _toggleMultiConnect() async {
    if (_isConnected) {
      _timer?.cancel();
      _timer = null;
      for (final client in _deviceClients.values) {
        client.disconnect();
      }
      _deviceClients.clear();
      _safeSetState(() {
        _isConnected = false;
        _autoSendEnabled = false;
        _client = null;
      });
      _addLog('Disconnected all selected GPS devices.');
      return;
    }

    final devices = _selectedDevices;
    if (devices.isEmpty) {
      _showSnack('Hãy chọn ít nhất một thiết bị GPS từ .env');
      return;
    }
    final incomplete = devices.where((device) => !device.isConfigured).toList();
    if (incomplete.isNotEmpty) {
      _showSnack('Thiết bị chưa đủ cấu hình trong .env: ${incomplete.map((d) => d.deviceCode).join(', ')}');
      return;
    }

    await _savePrefs();
    _safeSetState(() {
      _isConnecting = true;
      _lastError = null;
    });
    final host = _hostController.text.trim();
    final port = int.tryParse(_portController.text.trim()) ?? 1883;
    _addLog('Connecting ${devices.length} selected device(s) to $host:$port...');
    try {
      for (final device in devices) {
        final client = MqttServerClient(host, device.clientId);
        client.port = port;
        await _configureTls(client);
        client.logging(on: false);
        client.keepAlivePeriod = 60;
        client.autoReconnect = false;
        client.onDisconnected = () {
          if (_deviceClients.remove(device.deviceCode) != null) {
            _timer?.cancel();
            _safeSetState(() {
              _isConnected = false;
              _autoSendEnabled = false;
              _client = null;
            });
            _addLog('MQTT disconnected: ${device.deviceCode}', isError: true);
          }
        };
        client.connectionMessage = MqttConnectMessage()
            .withClientIdentifier(device.clientId)
            .authenticateAs(device.username, device.password)
            .startClean()
            .withWillQos(MqttQos.atLeastOnce);
        await client.connect();
        if (client.connectionStatus?.state != MqttConnectionState.connected) {
          client.disconnect();
          throw StateError('${device.deviceCode}: MQTT connection failed');
        }
        _deviceClients[device.deviceCode] = client;
        _addLog('MQTT connected: ${device.deviceCode} -> ${device.topic}', isSuccess: true);
      }
      _safeSetState(() {
        _isConnected = true;
        _client = _deviceClients.values.first;
        _lastTopic = devices.map((device) => device.topic).join('\n');
      });
    } catch (e) {
      for (final client in _deviceClients.values) {
        client.disconnect();
      }
      _deviceClients.clear();
      _safeSetState(() => _lastError = e.toString());
      _addLog('MQTT connection failed: $e', isError: true);
      _showSnack('Lỗi kết nối: $e');
    } finally {
      _safeSetState(() => _isConnecting = false);
    }
  }

  /*
  Future<void> _toggleConnect() async {
    if (_isConnected) {
      _timer?.cancel();
      _timer = null;
      _autoSendEnabled = false;
      _client?.disconnect();
      _secondaryClient?.disconnect();
      return;
    }

    final deviceCode = _deviceCode;
    final credentialRef = _credentialRefController.text.trim();
    final secretKey = _secretKeyController.text.trim();
    final mqttPassword = _mqttPasswordController.text.trim();
    final username = _mqttUsername;
    final clientId = _mqttClientId;
    final topic = _telemetryTopic;
    final secondary = _secondaryDevice;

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

    if (clientId.isEmpty || username.isEmpty || topic.isEmpty) {
      _showSnack('MQTT Client ID, Username and Topic are required');
      return;
    }
    if (_secondaryRequested && !secondary.isConfigured) {
      _showSnack('Thiết bị GPS 2 phải điền đủ cấu hình, hoặc để trống toàn bộ.');
      return;
    }

    await _savePrefs();

    _safeSetState(() {
      _isConnecting = true;
      _lastError = null;
    });
    _addLog(
      'Connecting to MQTT broker ${_hostController.text.trim()}:${_portController.text.trim()}...',
    );

    final host = _hostController.text.trim();
    final port = int.tryParse(_portController.text.trim()) ?? 1883;

    final client = MqttServerClient(host, clientId);
    client.port = port;
    await _configureTls(client);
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
      if (secondary.isConfigured) {
        _secondaryClient = await _connectSecondary(host, port, secondary);
      }
      _safeSetState(() {
        _isConnected = true;
        _lastTopic = secondary.isConfigured ? '$_telemetryTopic\n${secondary.topic}' : _telemetryTopic;
      });
      _addLog('MQTT connected as $username. Topic: $_telemetryTopic', isSuccess: true);
      if (secondary.isConfigured) {
        _addLog('MQTT connected as ${secondary.username}. Topic: ${secondary.topic}', isSuccess: true);
      }
      debugPrint('MQTT Connected as $username → $_telemetryTopic');
    } catch (e) {
      debugPrint('MQTT Connect failed: $e');
      client.disconnect();
      _secondaryClient?.disconnect();
      _secondaryClient = null;
      _client = null;
      _safeSetState(() => _lastError = e.toString());
      _addLog('MQTT connection failed: $e', isError: true);
      _showSnack('Lỗi kết nối: $e');
    } finally {
      _safeSetState(() => _isConnecting = false);
    }
  }

  */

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

  Future<void> _sendTelemetryToSelected({required bool isAuto}) async {
    if (!_isConnected || _deviceClients.isEmpty || _sending) return;
    _sending = true;
    try {
      final position = await _determinePosition();
      if (!mounted) return;
      if (position == null) {
        _safeSetState(() => _lastError = 'Không lấy được vị trí GPS.');
        if (!isAuto) _showSnack('Chưa có GPS. Bật Location rồi thử lại.');
        return;
      }
      final capturedAt = DateTime.now().toUtc();
      final current = _PositionSample(
        latitude: position.latitude,
        longitude: position.longitude,
        accuracy: position.accuracy,
        capturedAt: capturedAt,
      );
      _positionHistory.add(current);
      _positionHistory.removeWhere(
        (sample) => sample.capturedAt.isBefore(capturedAt.subtract(const Duration(minutes: 11))),
      );

      final published = <String>[];
      for (final device in _selectedDevices) {
        final client = _deviceClients[device.deviceCode];
        if (client == null) continue;
        var sample = current;
        if (device.delaySeconds > 0) {
          final target = capturedAt.subtract(Duration(seconds: device.delaySeconds));
          sample = _positionHistory.reversed.firstWhere(
            (item) => !item.capturedAt.isAfter(target),
            orElse: () => current,
          );
        }
        final messageId = await _publishTelemetryForDevice(
          client,
          device,
          latitude: sample.latitude,
          longitude: sample.longitude,
          accuracy: sample.accuracy,
          recordedAtIso: _recordedAtIso(sample.capturedAt.millisecondsSinceEpoch),
          epochMillis: sample.capturedAt.millisecondsSinceEpoch,
        );
        published.add('${device.deviceCode} (PUBACK #$messageId)');
      }
      _safeSetState(() {
        _currentPosition = position;
        _sequenceNo++;
        _lastError = null;
        _lastTopic = _selectedDevices.map((device) => device.topic).join('\n');
      });
      _addLog(
        'PUBLISH CONFIRMED #$_sequenceNo -> ${published.join(', ')} | '
        '${position.latitude.toStringAsFixed(6)}, ${position.longitude.toStringAsFixed(6)}',
        isSuccess: true,
      );
      if (!isAuto) _showSnack('Đã gửi telemetry cho ${published.length} thiết bị');
    } catch (e) {
      _safeSetState(() => _lastError = e.toString());
      _addLog('Telemetry publish failed: $e', isError: true);
      if (!isAuto) _showSnack('Gửi thất bại: $e');
    } finally {
      _sending = false;
    }
  }

  Future<void> _sendTelemetry({bool isAuto = false}) async {
    await _sendTelemetryToSelected(isAuto: isAuto);
    return;
    /* Legacy single-device publisher retained temporarily.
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
      final capturedAt = DateTime.now().toUtc();
      final epochMillis = capturedAt.millisecondsSinceEpoch;
      final recordedAtIso = _recordedAtIso(epochMillis);
      _positionHistory.add(_PositionSample(
        latitude: lat,
        longitude: lon,
        accuracy: accuracy,
        capturedAt: capturedAt,
      ));
      _positionHistory.removeWhere(
        (sample) => sample.capturedAt.isBefore(capturedAt.subtract(const Duration(minutes: 11))),
      );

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
      var secondaryPublished = false;
      if (_secondaryClient != null) {
        final targetTime = capturedAt.subtract(Duration(seconds: _secondaryDelaySeconds));
        _PositionSample? delayedSample;
        for (final sample in _positionHistory.reversed) {
          if (!sample.capturedAt.isAfter(targetTime)) {
            delayedSample = sample;
            break;
          }
        }
        if (delayedSample != null) {
          _publishTelemetryForDevice(
            _secondaryClient!,
            _secondaryDevice,
            latitude: delayedSample.latitude,
            longitude: delayedSample.longitude,
            accuracy: delayedSample.accuracy,
            recordedAtIso: _recordedAtIso(delayedSample.capturedAt.millisecondsSinceEpoch),
            epochMillis: delayedSample.capturedAt.millisecondsSinceEpoch,
          );
          secondaryPublished = true;
        }
      }

      _safeSetState(() {
        _sequenceNo++;
        _lastTopic = secondaryPublished ? '$topic\n${_secondaryDevice.topic}' : topic;
        _lastError = null;
      });
      _addLog(
        'PUBLISH OK #$_sequenceNo -> $topic${secondaryPublished ? ' + ${_secondaryDevice.topic} (trễ ${_secondaryDelaySeconds}s)' : ''} '
        '| ${lat.toStringAsFixed(6)}, ${lon.toStringAsFixed(6)}',
        isSuccess: true,
      );
      if (_secondaryClient != null && !secondaryPublished) {
        _addLog('GPS 2 đang chờ đủ ${_secondaryDelaySeconds}s lịch sử vị trí trước khi gửi.');
      }

      if (!isAuto) {
        _showSnack('Đã gửi telemetry ($topic)', duration: const Duration(seconds: 1));
      }
    } catch (e) {
      debugPrint('Send failed: $e');
      _safeSetState(() => _lastError = e.toString());
      _addLog('Telemetry publish failed: $e', isError: true);
      if (!isAuto) {
        _showSnack('Gửi thất bại: $e');
      }
    } finally {
      _sending = false;
    }
  */
  }

  Future<int> _publishTelemetryForDevice(
    MqttServerClient client,
    _VirtualGpsDeviceConfig device, {
    required double latitude,
    required double longitude,
    required double accuracy,
    required String recordedAtIso,
    required int epochMillis,
  }) async {
    final nonce = const Uuid().v4().replaceAll('-', '');
    const batteryLevel = 80;
    const signalQuality = 25;
    const sourceType = 'GPS';
    const eventType = 'POSITION';
    const firmwareVersion = 'flutter-emulator-1.0.0';
    final canonicalPayload = [
      'v2',
      _encoded(device.deviceCode),
      _encoded(device.credentialRef),
      '', '', _encoded(nonce), eventType,
      _canonicalDecimal(latitude),
      _canonicalDecimal(longitude),
      _canonicalDecimal(accuracy),
      sourceType, '', '', batteryLevel.toString(), signalQuality.toString(),
      _encoded(firmwareVersion), '0', epochMillis.toString(),
    ].join('|');
    final signature = base64UrlEncode(
      Hmac(sha256, utf8.encode(device.secretKey)).convert(utf8.encode(canonicalPayload)).bytes,
    ).replaceAll('=', '');
    final payload = jsonEncode(<String, Object?>{
      'deviceCode': device.deviceCode,
      'credentialRef': device.credentialRef,
      'protocolVersion': 2,
      'eventType': eventType,
      'sourceType': sourceType,
      'batteryLevel': batteryLevel,
      'signalQuality': signalQuality,
      'sequenceNo': _sequenceNo,
      'firmwareVersion': firmwareVersion,
      'buffered': false,
      'latitude': latitude,
      'longitude': longitude,
      'accuracyMeters': accuracy,
      'recordedAt': recordedAtIso,
      'nonce': nonce,
      'signature': signature,
    });
    final builder = MqttClientPayloadBuilder()..addString(payload);
    // `publishMessage` only queues the packet locally. For QoS 1, wait for the
    // broker's PUBACK before showing success in the UI.
    final publishAcknowledged = client.published;
    if (publishAcknowledged == null) {
      throw StateError('MQTT publish acknowledgement stream is unavailable.');
    }
    final acknowledgement = Completer<int>();
    late final StreamSubscription<MqttPublishMessage> subscription;
    subscription = publishAcknowledged.listen((message) {
      final acknowledgedId = message.variableHeader?.messageIdentifier;
      if (acknowledgedId != null && !acknowledgement.isCompleted) {
        acknowledgement.complete(acknowledgedId);
      }
    });
    try {
      final messageId = client.publishMessage(
        device.topic,
        MqttQos.atLeastOnce,
        builder.payload!,
      );
      final acknowledgedId = await acknowledgement.future.timeout(
        const Duration(seconds: 8),
        onTimeout: () => throw TimeoutException(
          'Broker did not acknowledge QoS 1 publish to ${device.topic}',
        ),
      );
      if (acknowledgedId != messageId) {
        throw StateError(
          'Unexpected PUBACK #$acknowledgedId while waiting for #$messageId',
        );
      }
      return messageId;
    } finally {
      await subscription.cancel();
    }
  }

  void _toggleAutoSend(bool? value) {
    final enable = value ?? false;
    _timer?.cancel();
    _timer = null;
    _safeSetState(() => _autoSendEnabled = enable);
    _addLog(enable ? 'Starting periodic telemetry stream (5s interval).' : 'Stopped periodic telemetry stream.');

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

  Widget _buildLogPanel() {
    return Container(
      height: 320,
      decoration: BoxDecoration(
        color: _surfaceColor,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: const Color(0xFF334155)),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Container(
            padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
            decoration: const BoxDecoration(
              color: _panelColor,
              borderRadius: BorderRadius.vertical(top: Radius.circular(15)),
            ),
            child: Row(
              children: [
                const Icon(Icons.terminal, color: Color(0xFF38BDF8), size: 18),
                const SizedBox(width: 8),
                const Expanded(
                  child: Text(
                    'TERMINAL LOG & TELEMETRY STREAM',
                    style: TextStyle(
                      color: Color(0xFFE2E8F0),
                      fontSize: 12,
                      fontWeight: FontWeight.bold,
                      letterSpacing: 1,
                    ),
                  ),
                ),
                TextButton.icon(
                  onPressed: _logs.isEmpty ? null : () => setState(_logs.clear),
                  icon: const Icon(Icons.delete_sweep, size: 16),
                  label: const Text('CLEAR'),
                ),
              ],
            ),
          ),
          Expanded(
            child: _logs.isEmpty
                ? const Center(
                    child: Text(
                      'No telemetry logs yet. Connect MQTT or send a position.',
                      style: TextStyle(color: Color(0xFF64748B), fontStyle: FontStyle.italic),
                    ),
                  )
                : ListView.builder(
                    controller: _logScrollController,
                    padding: const EdgeInsets.all(12),
                    itemCount: _logs.length,
                    itemBuilder: (context, index) {
                      final log = _logs[index];
                      final time = '${log.timestamp.hour.toString().padLeft(2, '0')}:${log.timestamp.minute.toString().padLeft(2, '0')}:${log.timestamp.second.toString().padLeft(2, '0')}';
                      final color = log.isError
                          ? const Color(0xFFF87171)
                          : log.isSuccess
                              ? const Color(0xFF4ADE80)
                              : const Color(0xFFCBD5E1);
                      return Padding(
                        padding: const EdgeInsets.only(bottom: 6),
                        child: RichText(
                          text: TextSpan(
                            style: const TextStyle(fontFamily: 'monospace', fontSize: 12.5, height: 1.4),
                            children: [
                              TextSpan(text: '[$time] ', style: const TextStyle(color: Color(0xFF64748B))),
                              TextSpan(text: log.message, style: TextStyle(color: color)),
                            ],
                          ),
                        ),
                      );
                    },
                  ),
          ),
        ],
      ),
    );
  }

  @override
  void dispose() {
    _timer?.cancel();
    _client?.disconnect();
    _hostController.dispose();
    _portController.dispose();
    _deviceCodeController.dispose();
    _mqttClientIdController.dispose();
    _mqttUsernameController.dispose();
    _mqttTopicController.dispose();
    _credentialRefController.dispose();
    _secretKeyController.dispose();
    _mqttPasswordController.dispose();
    _logScrollController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final fieldsEnabled = !_isConnected && !_isConnecting;

    return Scaffold(
      appBar: AppBar(
        backgroundColor: _surfaceColor,
        title: const Row(
          children: [
            Icon(Icons.gps_fixed, color: Color(0xFF38BDF8)),
            SizedBox(width: 10),
            Text(
              'VENTOURKIDS GPS DEVICE EMULATOR',
              style: TextStyle(fontSize: 15, fontWeight: FontWeight.bold, letterSpacing: .7),
            ),
          ],
        ),
      ),
      body: SingleChildScrollView(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Container(
              padding: const EdgeInsets.all(16),
              decoration: BoxDecoration(
                color: _panelColor,
                borderRadius: BorderRadius.circular(16),
                border: Border.all(color: const Color(0xFF334155)),
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
            const Row(
              children: [
                Icon(Icons.settings_input_component, color: Color(0xFF3B82F6)),
                SizedBox(width: 8),
                Text(
                  'BROKER & DEVICE CONFIGURATION',
                  style: TextStyle(fontWeight: FontWeight.bold, letterSpacing: .5),
                ),
              ],
            ),
            const SizedBox(height: 12),
            const Text(
              'App đọc GPS điện thoại thật (không fake lộ trình). '
              'Paste credential từ DeviceRegistry issue/reveal.',
              style: TextStyle(fontSize: 13, color: _mutedColor),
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
            const SizedBox(height: 4),
            SwitchListTile.adaptive(
              contentPadding: EdgeInsets.zero,
              value: _mqttTlsEnabled,
              onChanged: fieldsEnabled
                  ? (enabled) => setState(() => _mqttTlsEnabled = enabled)
                  : null,
              title: const Text('Use TLS certificate verification'),
              subtitle: Text(
                _mqttTlsEnabled
                    ? (_mqttCaPem.trim().isEmpty
                        ? 'CA certificate is required before connecting.'
                        : 'CA certificate is configured on this phone.')
                    : 'Plain MQTT is intended only for local or tunnel testing.',
                style: const TextStyle(fontSize: 12, color: _mutedColor),
              ),
              secondary: const Icon(Icons.verified_user_outlined),
            ),
            Align(
              alignment: Alignment.centerLeft,
              child: OutlinedButton.icon(
                onPressed: fieldsEnabled ? _showCaCertificateDialog : null,
                icon: const Icon(Icons.key_outlined, size: 18),
                label: Text(_mqttCaPem.trim().isEmpty ? 'PASTE CA.CRT' : 'VIEW / REPLACE CA.CRT'),
              ),
            ),
            const SizedBox(height: 12),
            Row(
              children: [
                Expanded(
                  child: Text(
                    'THIẾT BỊ GPS',
                    style: TextStyle(
                      color: Theme.of(context).colorScheme.secondary,
                      fontWeight: FontWeight.bold,
                      letterSpacing: .5,
                    ),
                  ),
                ),
                OutlinedButton.icon(
                  onPressed: fieldsEnabled ? () => _showDeviceProfileDialog() : null,
                  icon: const Icon(Icons.add, size: 18),
                  label: const Text('THÊM THIẾT BỊ'),
                ),
              ],
            ),
            const SizedBox(height: 6),
            const Text(
              'Chọn một hoặc nhiều thiết bị. Có thể thêm/sửa/xóa profile ngay trên điện thoại; profile được lưu cục bộ và không cần build lại APK.',
              style: TextStyle(fontSize: 12, color: _mutedColor),
            ),
            const SizedBox(height: 6),
            if (_configuredDevices.isEmpty)
              const Text(
                'Chưa tìm thấy DEVICE_CODE trong .env.',
                style: TextStyle(color: Colors.orangeAccent),
              )
            else
              ..._configuredDevices.map(
                (device) => CheckboxListTile(
                  contentPadding: EdgeInsets.zero,
                  value: _selectedDeviceCodes.contains(device.deviceCode),
                  onChanged: fieldsEnabled
                      ? (selected) => setState(() {
                            if (selected ?? false) {
                              _selectedDeviceCodes.add(device.deviceCode);
                            } else {
                              _selectedDeviceCodes.remove(device.deviceCode);
                            }
                          })
                      : null,
                  title: Text(device.deviceCode),
                  subtitle: Text(
                    '${device.topic.isEmpty ? 'Thiếu MQTT_TOPIC' : device.topic}'
                    '${device.delaySeconds > 0 ? ' • trễ ${device.delaySeconds}s' : ''}',
                    style: const TextStyle(fontFamily: 'monospace', fontSize: 11),
                  ),
                  secondary: Row(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Icon(
                        device.isConfigured ? Icons.gps_fixed : Icons.warning_amber_rounded,
                        color: device.isConfigured ? Colors.greenAccent : Colors.orangeAccent,
                      ),
                      if (_runtimeDevices.any((item) => item.deviceCode == device.deviceCode))
                        PopupMenuButton<String>(
                          enabled: fieldsEnabled,
                          onSelected: (action) {
                            if (action == 'edit') {
                              _showDeviceProfileDialog(existing: device);
                            } else if (action == 'delete') {
                              _deleteRuntimeDevice(device.deviceCode);
                            }
                          },
                          itemBuilder: (context) => const [
                            PopupMenuItem(value: 'edit', child: Text('Sửa profile')),
                            PopupMenuItem(value: 'delete', child: Text('Xóa profile')),
                          ],
                        ),
                    ],
                  ),
                ),
              ),
            const SizedBox(height: 16),
            ElevatedButton(
              onPressed: _isConnecting ? null : _toggleMultiConnect,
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
            /* REMOVE-LEGACY-BEGIN
            TextField(
              controller: _deviceCodeController,
              decoration: const InputDecoration(
                labelText: 'Device Code',
                helperText: 'Paste the device code from provisioning',
                border: OutlineInputBorder(),
              ),
              enabled: fieldsEnabled,
            ),
            const SizedBox(height: 12),
            TextField(
              controller: _mqttClientIdController,
              decoration: const InputDecoration(
                labelText: 'MQTT Client ID',
                helperText: 'Paste the exact value from provisioning',
                border: OutlineInputBorder(),
              ),
              enabled: fieldsEnabled,
            ),
            const SizedBox(height: 12),
            TextField(
              controller: _mqttUsernameController,
              decoration: const InputDecoration(
                labelText: 'MQTT Username',
                helperText: 'Paste the exact value from provisioning',
                border: OutlineInputBorder(),
              ),
              enabled: fieldsEnabled,
            ),
            const SizedBox(height: 12),
            TextField(
              controller: _mqttTopicController,
              decoration: const InputDecoration(
                labelText: 'MQTT Topic',
                helperText: 'Paste the exact value from provisioning',
                border: OutlineInputBorder(),
              ),
              enabled: fieldsEnabled,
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
            const SizedBox(height: 12),
            ExpansionTile(
              tilePadding: EdgeInsets.zero,
              title: const Text('Thiết bị GPS 2 (tuỳ chọn)'),
              subtitle: const Text('Cùng điện thoại, kết nối MQTT và ký telemetry riêng cho xe thứ hai.'),
              children: [
                TextField(controller: _secondaryDeviceCodeController, enabled: fieldsEnabled,
                  decoration: const InputDecoration(labelText: 'Device Code 2', border: OutlineInputBorder())),
                const SizedBox(height: 8),
                TextField(
                  controller: _secondaryDelaySecondsController,
                  enabled: fieldsEnabled,
                  keyboardType: TextInputType.number,
                  decoration: const InputDecoration(
                    labelText: 'Độ trễ GPS 2 (giây)',
                    helperText: 'Mặc định 30 giây: mô phỏng xe 2 đi sau xe 1 cùng lộ trình.',
                    border: OutlineInputBorder(),
                  ),
                ),
                const SizedBox(height: 8),
                TextField(controller: _secondaryMqttClientIdController, enabled: fieldsEnabled,
                  decoration: const InputDecoration(labelText: 'MQTT Client ID 2', border: OutlineInputBorder())),
                const SizedBox(height: 8),
                TextField(controller: _secondaryMqttUsernameController, enabled: fieldsEnabled,
                  decoration: const InputDecoration(labelText: 'MQTT Username 2', border: OutlineInputBorder())),
                const SizedBox(height: 8),
                TextField(controller: _secondaryMqttTopicController, enabled: fieldsEnabled,
                  decoration: const InputDecoration(labelText: 'MQTT Topic 2', border: OutlineInputBorder())),
                const SizedBox(height: 8),
                TextField(controller: _secondaryCredentialRefController, enabled: fieldsEnabled,
                  decoration: const InputDecoration(labelText: 'credentialRef 2', border: OutlineInputBorder())),
                const SizedBox(height: 8),
                TextField(controller: _secondarySecretKeyController, enabled: fieldsEnabled, obscureText: true,
                  decoration: const InputDecoration(labelText: 'Secret Key 2', border: OutlineInputBorder())),
                const SizedBox(height: 8),
                TextField(controller: _secondaryMqttPasswordController, enabled: fieldsEnabled, obscureText: true,
                  decoration: const InputDecoration(labelText: 'MQTT Password 2', border: OutlineInputBorder())),
              ],
            ),
            const SizedBox(height: 16),
            ElevatedButton(
              onPressed: _isConnecting ? null : _toggleMultiConnect,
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
            REMOVE-LEGACY-END */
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
              'Topic: ${_lastTopic ?? _selectedTopics}',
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
              tileColor: _surfaceColor,
              shape: RoundedRectangleBorder(
                borderRadius: BorderRadius.circular(8),
              ),
            ),
            const SizedBox(height: 16),
                ],
              ),
            ),
            _buildLogPanel(),
          ],
        ),
      ),
    );
  }
}
