import 'dart:async';
import 'dart:typed_data';

class OrtSession {
  OrtSession();

  factory OrtSession.fromBuffer(Uint8List bytes, OrtSessionOptions options) {
    return OrtSession();
  }

  List<String> get inputNames => ['input'];

  List<OrtValue?> run(OrtRunOptions options, Map<String, dynamic> inputs) {
    return <OrtValue?>[];
  }

  void release() {}
}

class OrtValue {
  Object? get value => null;
  void release() {}
}

class OrtRunOptions {
  void release() {}
}

class OrtSessionOptions {
  void setIntraOpNumThreads(int threads) {}
  void setSessionGraphOptimizationLevel(dynamic level) {}
  void release() {}
}

class OrtEnv {
  static final OrtEnv instance = OrtEnv();
  void init() {}
  void release() {}
}

class GraphOptimizationLevel {
  static const ortEnableAll = 1;
}

class OrtValueTensor extends OrtValue {
  static OrtValueTensor createTensorWithDataList(dynamic data, List<int> shape) => OrtValueTensor();
}
