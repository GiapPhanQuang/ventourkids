import 'package:shared_preferences/shared_preferences.dart';

import '../../domain/entities/media_activity_record.dart';

abstract interface class MediaActivityLocalDataSource {
  Future<List<MediaActivityRecord>> getRecords(String tourId);

  Future<void> saveRecord(MediaActivityRecord record);

  Future<void> deleteRecord(String id);
}

class MediaActivityLocalDataSourceImpl implements MediaActivityLocalDataSource {
  const MediaActivityLocalDataSourceImpl();

  static const _storageKey = 'media_activity_records_v1';

  @override
  Future<List<MediaActivityRecord>> getRecords(String tourId) async {
    final prefs = await SharedPreferences.getInstance();
    final records = MediaActivityRecord.decodeList(
      prefs.getString(_storageKey),
    );
    return records.where((record) => record.tourId == tourId).toList()
      ..sort((a, b) => b.startedAt.compareTo(a.startedAt));
  }

  @override
  Future<void> saveRecord(MediaActivityRecord record) async {
    final prefs = await SharedPreferences.getInstance();
    final records = MediaActivityRecord.decodeList(
      prefs.getString(_storageKey),
    );
    final updated = [record, ...records.where((item) => item.id != record.id)];
    await prefs.setString(_storageKey, MediaActivityRecord.encodeList(updated));
  }

  @override
  Future<void> deleteRecord(String id) async {
    final prefs = await SharedPreferences.getInstance();
    final records = MediaActivityRecord.decodeList(
      prefs.getString(_storageKey),
    );
    await prefs.setString(
      _storageKey,
      MediaActivityRecord.encodeList(
        records.where((record) => record.id != id).toList(),
      ),
    );
  }
}
