import 'dart:io';
import 'dart:math' as math;

import 'package:google_mlkit_face_detection/google_mlkit_face_detection.dart';
import 'package:image/image.dart' as img;
import 'package:tflite_flutter/tflite_flutter.dart';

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

  static const defaultModelAssetPath =
      'assets/models/mobile_face_embedding.tflite';
  static const modelName = 'mobile_face_embedding';
  static const modelVersion = 'tflite-mobile-v1';

  final FaceDetector _faceDetector;
  final String _modelAssetPath;
  Interpreter? _interpreter;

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

    final interpreter = await _loadInterpreter();
    final inputTensor = interpreter.getInputTensor(0);
    final inputShape = inputTensor.shape;
    if (inputShape.length != 4 || inputShape[0] != 1 || inputShape[3] != 3) {
      throw MobileFaceEmbeddingException(
        'Model TFLite phải có input dạng [1, height, width, 3]. '
        'Input hiện tại: $inputShape.',
      );
    }

    final inputHeight = inputShape[1];
    final inputWidth = inputShape[2];
    final crop = _cropFace(decoded, faces.first);
    final resized = img.copyResize(
      crop,
      width: inputWidth,
      height: inputHeight,
    );
    final input = _imageToFloatInput(resized);

    final outputShape = interpreter.getOutputTensor(0).shape;
    final outputSize = outputShape.fold<int>(1, (size, value) => size * value);
    final output = [List<double>.filled(outputSize, 0)];

    interpreter.run(input, output);

    return MobileFaceEmbedding(
      embedding: _l2Normalize(output.first),
      faceCount: faces.length,
      modelName: modelName,
      modelVersion: modelVersion,
      qualityScore: _qualityScore(decoded, faces.first),
      imageUrl: 'mobile://face/${_fileName(imagePath)}',
    );
  }

  Future<Interpreter> _loadInterpreter() async {
    final current = _interpreter;
    if (current != null) {
      return current;
    }
    try {
      final options = InterpreterOptions()..threads = 2;
      final interpreter = await Interpreter.fromAsset(
        _modelAssetPath,
        options: options,
      );
      _interpreter = interpreter;
      return interpreter;
    } on Object catch (error) {
      throw MobileFaceEmbeddingException(
        'Chưa cấu hình model TensorFlow Lite hợp lệ. '
        'Hãy thay $_modelAssetPath bằng model FaceNet/MobileFaceNet .tflite. '
        'Chi tiết: $error',
      );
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

  List<List<List<List<double>>>> _imageToFloatInput(img.Image image) {
    return [
      List.generate(image.height, (y) {
        return List.generate(image.width, (x) {
          final pixel = image.getPixel(x, y);
          return [
            (pixel.r.toDouble() - 127.5) / 128.0,
            (pixel.g.toDouble() - 127.5) / 128.0,
            (pixel.b.toDouble() - 127.5) / 128.0,
          ];
        });
      }),
    ];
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
    _interpreter?.close();
  }
}
