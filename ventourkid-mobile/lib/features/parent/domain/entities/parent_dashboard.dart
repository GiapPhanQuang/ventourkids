enum ParentQuickActionKind { trackingMap, livestream, media, aiAssistant }

enum ParentAlertKind { confirmed, warning, location }

class ParentDashboardData {
  const ParentDashboardData({
    required this.updatedLabel,
    required this.notificationCount,
    required this.currentJourney,
    required this.quickActions,
    required this.recentAlerts,
    this.child,
  });

  final String updatedLabel;
  final int notificationCount;
  final ParentJourneySummary currentJourney;
  final List<ParentQuickAction> quickActions;
  final List<ParentAlert> recentAlerts;
  final ParentChildSummary? child;
}

class ParentJourneySummary {
  const ParentJourneySummary({
    required this.name,
    required this.statusLabel,
    required this.remainingDistance,
    required this.estimatedArrival,
    required this.punctualityLabel,
  });

  final String name;
  final String statusLabel;
  final String remainingDistance;
  final String estimatedArrival;
  final String punctualityLabel;
}

class ParentQuickAction {
  const ParentQuickAction({required this.kind, required this.label});

  final ParentQuickActionKind kind;
  final String label;
}

class ParentAlert {
  const ParentAlert({
    required this.kind,
    required this.title,
    required this.timeLabel,
  });

  final ParentAlertKind kind;
  final String title;
  final String timeLabel;
}

class ParentChildSummary {
  const ParentChildSummary({required this.name, required this.statusLabel});

  final String name;
  final String statusLabel;
}
