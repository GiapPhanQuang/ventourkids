enum GuideGpsPermission { granted, denied, deniedForever }

enum GuideGpsGateKind {
  allow,
  blockedServiceOff,
  blockedPermission,
  needsOverride,
}

class GuideGpsClassification {
  const GuideGpsClassification(this.kind);

  final GuideGpsGateKind kind;

  bool get canProceed => kind == GuideGpsGateKind.allow;
}

/// GPS ON + permission + a POSITION in the last [freshness] (~90s / two missed heartbeats).
GuideGpsClassification classifyGuideGps({
  required bool serviceEnabled,
  required GuideGpsPermission permission,
  required DateTime? lastFixAt,
  required DateTime now,
  Duration freshness = const Duration(seconds: 90),
}) {
  if (!serviceEnabled) {
    return const GuideGpsClassification(GuideGpsGateKind.blockedServiceOff);
  }
  if (permission != GuideGpsPermission.granted) {
    return const GuideGpsClassification(GuideGpsGateKind.blockedPermission);
  }
  if (lastFixAt != null && now.difference(lastFixAt) <= freshness) {
    return const GuideGpsClassification(GuideGpsGateKind.allow);
  }
  return const GuideGpsClassification(GuideGpsGateKind.needsOverride);
}
