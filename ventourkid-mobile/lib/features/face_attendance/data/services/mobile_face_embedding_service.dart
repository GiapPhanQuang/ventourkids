import 'dart:io';
import 'dart:math' as math;
import 'dart:typed_data';

import 'package:flutter/services.dart';
import 'package:google_mlkit_face_detection/google_mlkit_face_detection.dart';
import 'package:image/image.dart' as img;
import 'package:onnxruntime/onnxruntime.dart';

import '../../domain/entities/mobile_face_embedding.dart';

class MobileFaceEmbeddingException implements Exception {
  const MobileFaceEmbeddingException(this.message);

  final String message;

  @override
  String toString() => message;
}

class MobileFaceEmbeddingService {
  MobileFaceEmbeddingService({
    FaceDetector? faceDetector,
    String modelAssetPath = defaultModelAssetPath,
  }) : _faceDetector =
           faceDetector ??
           FaceDetector(
             options: FaceDetectorOptions(
               performanceMode: FaceDetectorMode.accurate,
               enableLandmarks: true,
               enableContours: false,
               enableClassification: false,
             ),
           ),
       _modelAssetPath = modelAssetPath;

  static const defaultModelAssetPath = 'assets/models/insightface_mobile.onnx';
  static const modelName = 'InsightFace';
  static const modelVersion = 'buffalo_l-mobile-onnx-v1';
  static const _inputWidth = 112;
  static const _inputHeight = 112;
  static const _inputChannels = 3;

  final FaceDetector _faceDetector;
  final String _modelAssetPath;
  OrtSession? _session;
  bool _ortInitialized = false;

  Future<MobileFaceEmbedding> createEmbedding(String imagePath) async {
    final file = File(imagePath);
    if (!await file.exists()) {
      throw const MobileFaceEmbeddingException('Không tìm thấy ảnh đã chọn.');
    }

    final faces = await _faceDetector.processImage(
      InputImage.fromFilePath(imagePath),
    );
    if (faces.isEmpty) {
      throw const MobileFaceEmbeddingException(
        'Không phát hiện khuôn mặt. Vui lòng chụp rõ mặt học sinh.',
      );
    }
    if (faces.length > 1) {
      throw const MobileFaceEmbeddingException(
        'Ảnh có nhiều khuôn mặt. Vui lòng chụp từng học sinh một.',
      );
    }

    final bytes = await file.readAsBytes();
    final decoded = img.decodeImage(bytes);
    if (decoded == null) {
      throw const MobileFaceEmbeddingException('Không đọc được ảnh khuôn mặt.');
    }

    final session = await _loadSession();
    final crop = _cropFace(decoded, faces.first);
    final resized = img.copyResize(
      crop,
      width: _inputWidth,
      height: _inputHeight,
    );
    final embedding = await _runOnnx(session, resized);

    return MobileFaceEmbedding(
      embedding: _l2Normalize(embedding),
      faceCount: faces.length,
      modelName: modelName,
      modelVersion: modelVersion,
      qualityScore: _qualityScore(decoded, faces.first),
      imageUrl: 'mobile://face/${_fileName(imagePath)}',
    );
  }

  Future<OrtSession> _loadSession() async {
    final current = _session;
    if (current != null) {
      return current;
    }
    try {
      if (!_ortInitialized) {
        OrtEnv.instance.init();
        _ortInitialized = true;
      }
      final sessionOptions = OrtSessionOptions()
        ..setIntraOpNumThreads(2)
        ..setSessionGraphOptimizationLevel(GraphOptimizationLevel.ortEnableAll);
      final rawAssetFile = await rootBundle.load(_modelAssetPath);
      final modelBytes = rawAssetFile.buffer.asUint8List();
      final session = OrtSession.fromBuffer(modelBytes, sessionOptions);
      _session = session;
      sessionOptions.release();
      return session;
    } on Object catch (error) {
      throw MobileFaceEmbeddingException(
        'Chưa cấu hình model ONNX hợp lệ. '
        'Hãy thay $_modelAssetPath bằng model InsightFace-compatible ONNX. '
        'Chi tiết: $error',
      );
    }
  }

  Future<List<double>> _runOnnx(OrtSession session, img.Image image) async {
    final inputName = session.inputNames.isEmpty
        ? 'input'
        : session.inputNames.first;
    final input = OrtValueTensor.createTensorWithDataList(
      _imageToNchwFloatInput(image),
      [1, _inputChannels, _inputHeight, _inputWidth],
    );
    final runOptions = OrtRunOptions();
    final outputs = <OrtValue?>[];
    try {
      outputs.addAll(session.run(runOptions, {inputName: input}));
      if (outputs.isEmpty || outputs.first == null) {
        throw const MobileFaceEmbeddingException(
          'Model ONNX không trả embedding.',
        );
      }
      final embedding = _flattenNumbers(outputs.first!.value);
      if (embedding.isEmpty) {
        throw const MobileFaceEmbeddingException(
          'Model ONNX trả embedding rỗng.',
        );
      }
      return embedding;
    } finally {
      input.release();
      runOptions.release();
      for (final output in outputs) {
        output?.release();
      }
    }
  }

  img.Image _cropFace(img.Image source, Face face) {
    final box = face.boundingBox;
    final expandX = box.width * 0.18;
    final expandY = box.height * 0.22;
    final left = (box.left - expandX).floor();
    final top = (box.top - expandY).floor();
    final right = (box.right + expandX).ceil();
    final bottom = (box.bottom + expandY).ceil();

    final x = _clamp(left, 0, source.width - 1);
    final y = _clamp(top, 0, source.height - 1);
    final cropRight = _clamp(right, x + 1, source.width);
    final cropBottom = _clamp(bottom, y + 1, source.height);

    return img.copyCrop(
      source,
      x: x,
      y: y,
      width: cropRight - x,
      height: cropBottom - y,
    );
  }

  Float32List _imageToNchwFloatInput(img.Image image) {
    final planeSize = image.width * image.height;
    final values = Float32List(_inputChannels * planeSize);
    for (var y = 0; y < image.height; y++) {
      for (var x = 0; x < image.width; x++) {
        final pixel = image.getPixel(x, y);
        final offset = y * image.width + x;
        values[offset] = (pixel.r.toDouble() - 127.5) / 128.0;
        values[planeSize + offset] = (pixel.g.toDouble() - 127.5) / 128.0;
        values[planeSize * 2 + offset] = (pixel.b.toDouble() - 127.5) / 128.0;
      }
    }
    return values;
  }

  List<double> _flattenNumbers(Object? value) {
    final result = <double>[];

    void collect(Object? item) {
      if (item is num) {
        result.add(item.toDouble());
        return;
      }
      if (item is Iterable) {
        for (final child in item) {
          collect(child);
        }
      }
    }

    collect(value);
    return result;
  }

  List<double> _l2Normalize(List<double> values) {
    final norm = math.sqrt(values.fold<double>(0, (sum, x) => sum + x * x));
    if (norm == 0) {
      return values;
    }
    return values.map((value) => value / norm).toList(growable: false);
  }

  double _qualityScore(img.Image image, Face face) {
    final box = face.boundingBox;
    final faceArea = box.width * box.height;
    final imageArea = image.width * image.height;
    if (imageArea == 0) {
      return 0;
    }
    return (faceArea / imageArea).clamp(0.0, 1.0).toDouble();
  }

  int _clamp(int value, int min, int max) {
    return math.max(min, math.min(max, value));
  }

  String _fileName(String path) {
    final parts = path.split(RegExp(r'[\\/]'));
    return parts.isEmpty ? 'capture.jpg' : parts.last;
  }

  void dispose() {
    _faceDetector.close();
    _session?.release();
    if (_ortInitialized) {
      OrtEnv.instance.release();
      _ortInitialized = false;
    }
  }
}
