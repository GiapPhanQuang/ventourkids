import '../../../livestream/data/datasources/livestream_remote_data_source.dart';
import '../../domain/entities/parent_dashboard.dart';
import '../../domain/repositories/parent_dashboard_repository.dart';
import '../datasources/parent_dashboard_local_data_source.dart';
import '../datasources/parent_dashboard_remote_data_source.dart';
import '../mappers/parent_dashboard_mapper.dart';

class ParentDashboardRepositoryImpl implements ParentDashboardRepository {
  const ParentDashboardRepositoryImpl({
    required ParentDashboardLocalDataSource localDataSource,
    required ParentDashboardRemoteDataSource remoteDataSource,
    required LivestreamRemoteDataSource livestreamRemoteDataSource,
  }) : _localDataSource = localDataSource,
       _remoteDataSource = remoteDataSource,
       _livestreamRemoteDataSource = livestreamRemoteDataSource;

  final ParentDashboardLocalDataSource _localDataSource;
  final ParentDashboardRemoteDataSource _remoteDataSource;
  final LivestreamRemoteDataSource _livestreamRemoteDataSource;

  @override
  Future<ParentDashboardData> getDashboard({
    String? selectedRosterStudentId,
  }) async {
    final base = await _localDataSource.getDashboard();

    try {
      final children = await _remoteDataSource.getLinkedChildren();
      if (children.isEmpty) {
        return base.copyWith(
          clearTrip: true,
          clearChild: true,
          children: const [],
          recentAlerts: const [],
          documents: const [],
          authorizations: const [],
          incidents: const [],
          mediaSubmissions: const [],
          postTourHistory: const [],
          isAccompanyingParent: false,
          schoolAllowsWelfareNote: false,
        );
      }

      final selectedChild = children.firstWhere(
        (child) => child.rosterStudentId == selectedRosterStudentId,
        orElse: () => children.first,
      );
      final currentTour = await _remoteDataSource.getCurrentTour(
        rosterStudentId: selectedChild.rosterStudentId,
      );
      final activeLivestreams = await _livestreamRemoteDataSource
          .getParentActiveLivestreams();

      return ParentDashboardMapper.mergeRemote(
        base: base,
        child: selectedChild,
        children: children.map(ParentDashboardMapper.mapChild).toList(),
        currentTour: currentTour,
        activeLivestreams: activeLivestreams,
      );
    } catch (_) {
      return base.copyWith(
        clearTrip: true,
        clearChild: true,
        children: const [],
        recentAlerts: const [],
        documents: const [],
        authorizations: const [],
        incidents: const [],
        mediaSubmissions: const [],
        postTourHistory: const [],
        isAccompanyingParent: false,
        schoolAllowsWelfareNote: false,
      );
    }
  }
}
