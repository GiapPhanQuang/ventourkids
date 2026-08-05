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
  await dotenv.load(fileName: ".env").catchError((_) => null);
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
  final _secretKeyController = TextEditingController();

  MqttServerClient? _client;
  bool _isConnected = false;
  bool _isConnecting = false;
  
  bool _autoSendEnabled = false;
  Timer? _timer;
  int _sequenceNo = 1;

  Position? _currentPosition;

  @override
  void initState() {
    super.initState();
    _loadPrefs();
    _determinePosition().then((pos) {
      setState(() => _currentPosition = pos);
    });
  }

  Future<void> _loadPrefs() async {
    final prefs = await SharedPreferences.getInstance();
    setState(() {
      _hostController.text = prefs.getString('host') ?? dotenv.env['MQTT_HOST'] ?? '0.tcp.ap.ngrok.io';
      _portController.text = prefs.getString('port') ?? dotenv.env['MQTT_PORT'] ?? '28337';
      _deviceCodeController.text = prefs.getString('deviceCode') ?? dotenv.env['DEVICE_CODE'] ?? 'VTK-GPS-03';
      _secretKeyController.text = prefs.getString('secretKey') ?? dotenv.env['SECRET_KEY'] ?? '';
    });
  }

  Future<void> _savePrefs() async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString('host', _hostController.text);
    await prefs.setString('port', _portController.text);
    await prefs.setString('deviceCode', _deviceCodeController.text);
    await prefs.setString('secretKey', _secretKeyController.text);
  }

  Future<Position?> _determinePosition() async {
    bool serviceEnabled;
    LocationPermission permission;

    serviceEnabled = await Geolocator.isLocationServiceEnabled();
    if (!serviceEnabled) {
      return null;
    }

    permission = await Geolocator.checkPermission();
    if (permission == LocationPermission.denied) {
      permission = await Geolocator.requestPermission();
      if (permission == LocationPermission.denied) {
        return null;
      }
    }

    if (permission == LocationPermission.deniedForever) {
      return null;
    }

    return await Geolocator.getCurrentPosition(
        desiredAccuracy: LocationAccuracy.high);
  }

  Future<void> _toggleConnect() async {
    if (_isConnected) {
      _client?.disconnect();
      return;
    }

    await _savePrefs();
    
    setState(() {
      _isConnecting = true;
    });

    final host = _hostController.text.trim();
    final port = int.tryParse(_portController.text.trim()) ?? 1883;

    _client = MqttServerClient(host, 'emulator_${const Uuid().v4().substring(0, 8)}');
    _client!.port = port;
    _client!.logging(on: true);
    _client!.keepAlivePeriod = 60;
    _client!.onDisconnected = () {
      setState(() {
        _isConnected = false;
        _autoSendEnabled = false;
        _timer?.cancel();
      });
      print('MQTT Disconnected');
    };

    try {
      await _client!.connect();
      setState(() {
        _isConnected = true;
      });
      print('MQTT Connected');
    } catch (e) {
      print('MQTT Connect failed: $e');
      _client?.disconnect();
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('Lỗi kết nối: $e')),
      );
    } finally {
      setState(() {
        _isConnecting = false;
      });
    }
  }

  String _canonicalDecimal(double? value) {
    if (value == null) return "";
    String s = value.toString();
    if (s.contains('.')) {
      s = s.replaceAll(RegExp(r'0*$'), '').replaceAll(RegExp(r'\.$'), '');
    }
    return s;
  }

  String _encoded(String? value) {
    if (value == null || value.trim().isEmpty) return "";
    return base64UrlEncode(utf8.encode(value.trim())).replaceAll('=', '');
  }

  Future<void> _sendTelemetry({bool isAuto = false}) async {
    if (!_isConnected || _client == null) return;
    
    final pos = await _determinePosition();
    if (pos != null) {
      setState(() => _currentPosition = pos);
    }

    final lat = pos?.latitude;
    final lon = pos?.longitude;
    final accuracy = pos?.accuracy;
    
    final deviceCode = _deviceCodeController.text.trim();
    final secretKey = _secretKeyController.text.trim();
    
    final nonce = const Uuid().v4().replaceAll('-', '');
    final now = DateTime.now().toUtc();
    final timeStr = "${now.toIso8601String().split('.')[0]}Z";
    final epochMillis = now.millisecondsSinceEpoch;

    final batteryLevel = 80;
    final signalQuality = 25;
    final sourceType = 'GPS';
    final eventType = 'POSITION';
    final firmwareVersion = 'flutter-emulator-1.0.0';
    final isBuffered = false;

    final canonicalPayload = [
      "v2",
      _encoded(deviceCode),
      _encoded(""), // credentialRef
      "", // bootId
      "", // eventId
      _encoded(nonce),
      eventType.toUpperCase(),
      _canonicalDecimal(lat),
      _canonicalDecimal(lon),
      _canonicalDecimal(accuracy),
      sourceType.toUpperCase(),
      "", // headingDegrees
      "", // altitudeMeters
      batteryLevel.toString(),
      signalQuality.toString(),
      _encoded(firmwareVersion),
      isBuffered ? "1" : "0",
      epochMillis.toString() // recordedAt epochMillis
    ].join('|');

    final hmac = Hmac(sha256, utf8.encode(secretKey));
    final digest = hmac.convert(utf8.encode(canonicalPayload));
    final signature = base64UrlEncode(digest.bytes).replaceAll('=', '');

    final payloadMap = {
      "deviceCode": deviceCode,
      "protocolVersion": 2, // Explicit trigger for V2
      "eventType": eventType,
      "sourceType": sourceType,
      "batteryLevel": batteryLevel,
      "signalQuality": signalQuality,
      "sequenceNo": _sequenceNo,
      "firmwareVersion": firmwareVersion,
      "buffered": isBuffered,
      if (lat != null) "latitude": lat,
      if (lon != null) "longitude": lon,
      if (accuracy != null) "accuracyMeters": accuracy,
      "recordedAt": timeStr,
      "nonce": nonce,
      "signature": signature
    };

    final payloadStr = jsonEncode(payloadMap);
    print('Sending payload: $payloadStr');

    final builder = MqttClientPayloadBuilder();
    builder.addString(payloadStr);

    final topic = 'ventourkids/v1/devices/device_$deviceCode/telemetry';
    _client!.publishMessage(topic, MqttQos.atLeastOnce, builder.payload!);

    setState(() {
      _sequenceNo++;
    });

    if (!isAuto) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Đã gửi telemetry thủ công!'), duration: Duration(seconds: 1)),
      );
    }
  }

  void _toggleAutoSend(bool? value) {
    setState(() {
      _autoSendEnabled = value ?? false;
      if (_autoSendEnabled) {
        _sendTelemetry(isAuto: true);
        _timer = Timer.periodic(const Duration(seconds: 5), (timer) {
          _sendTelemetry(isAuto: true);
        });
      } else {
        _timer?.cancel();
      }
    });
  }

  @override
  void dispose() {
    _timer?.cancel();
    _client?.disconnect();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('VTK GPS Emulator'),
        backgroundColor: Theme.of(context).colorScheme.inversePrimary,
      ),
      body: SingleChildScrollView(
        padding: const EdgeInsets.all(16.0),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Row(
              children: [
                Expanded(
                  flex: 3,
                  child: TextField(
                    controller: _hostController,
                    decoration: const InputDecoration(labelText: 'MQTT Host', border: OutlineInputBorder()),
                    enabled: !_isConnected && !_isConnecting,
                  ),
                ),
                const SizedBox(width: 8),
                Expanded(
                  flex: 1,
                  child: TextField(
                    controller: _portController,
                    decoration: const InputDecoration(labelText: 'Port', border: OutlineInputBorder()),
                    keyboardType: TextInputType.number,
                    enabled: !_isConnected && !_isConnecting,
                  ),
                ),
              ],
            ),
            const SizedBox(height: 12),
            TextField(
              controller: _deviceCodeController,
              decoration: const InputDecoration(labelText: 'Device Code', border: OutlineInputBorder()),
              enabled: !_isConnected && !_isConnecting,
            ),
            const SizedBox(height: 12),
            TextField(
              controller: _secretKeyController,
              decoration: const InputDecoration(labelText: 'Secret Key (Base64)', border: OutlineInputBorder()),
              enabled: !_isConnected && !_isConnecting,
            ),
            const SizedBox(height: 16),
            ElevatedButton(
              onPressed: _isConnecting ? null : _toggleConnect,
              style: ElevatedButton.styleFrom(
                backgroundColor: _isConnected ? Colors.red.shade100 : Colors.teal.shade100,
                padding: const EdgeInsets.symmetric(vertical: 16),
              ),
              child: _isConnecting 
                ? const CircularProgressIndicator() 
                : Text(_isConnected ? 'NGẮT KẾT NỐI' : 'KẾT NỐI'),
            ),
            const Divider(height: 32),
            Text(
              'Trạng thái: ${_isConnected ? 'Đã kết nối' : 'Chưa kết nối'}',
              style: TextStyle(fontWeight: FontWeight.bold, color: _isConnected ? Colors.green : Colors.red),
            ),
            const SizedBox(height: 8),
            Text(
              'Toạ độ GPS hiện tại: ${_currentPosition != null ? '${_currentPosition!.latitude}, ${_currentPosition!.longitude}' : 'Đang lấy...'}',
            ),
            const SizedBox(height: 16),
            ElevatedButton.icon(
              onPressed: _isConnected ? () => _sendTelemetry(isAuto: false) : null,
              icon: const Icon(Icons.send),
              label: const Text('GỬI TOẠ ĐỘ NGAY'),
              style: ElevatedButton.styleFrom(padding: const EdgeInsets.symmetric(vertical: 16)),
            ),
            const SizedBox(height: 16),
            CheckboxListTile(
              title: const Text('Gửi tự động mỗi 5 giây'),
              value: _autoSendEnabled,
              onChanged: _isConnected ? _toggleAutoSend : null,
              tileColor: Colors.grey.shade100,
              shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(8)),
            ),
          ],
        ),
      ),
    );
  }
}
