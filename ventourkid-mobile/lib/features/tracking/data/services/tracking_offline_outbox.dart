import 'dart:convert';

import 'package:shared_preferences/shared_preferences.dart';

import '../datasources/tracking_remote_data_source.dart';

class TrackingOfflineOutbox {
  static const _storageKey = 'ventourkids.tracking.command_outbox.v1';

  Future<void> enqueueIncident(String operationPlanId, Map<String, dynamic> payload) async {
    final preferences = await SharedPreferences.getInstance();
    final queued = preferences.getStringList(_storageKey) ?? <String>[];
    queued.add(jsonEncode({
      'type': 'CREATE_INCIDENT',
      'operationPlanId': operationPlanId,
      'payload': {...payload, 'offlineCreated': true},
    }));
    await preferences.setStringList(_storageKey, queued);
  }

  Future<int> flush(TrackingRemoteDataSource remoteDataSource) async {
    final preferences = await SharedPreferences.getInstance();
    final queued = preferences.getStringList(_storageKey) ?? <String>[];
    if (queued.isEmpty) return 0;
    final remaining = <String>[];
    var sent = 0;
    for (final encoded in queued) {
      try {
        final command = jsonDecode(encoded);
        if (command is! Map || command['type'] != 'CREATE_INCIDENT') continue;
        await remoteDataSource.createIncident(
          command['operationPlanId'].toString(),
          Map<String, dynamic>.from(command['payload'] as Map),
        );
        sent++;
      } catch (_) {
        remaining.add(encoded);
      }
    }
    await preferences.setStringList(_storageKey, remaining);
    return sent;
  }
}
