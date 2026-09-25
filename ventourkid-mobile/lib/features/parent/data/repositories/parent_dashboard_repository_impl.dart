import '../../domain/entities/parent_dashboard.dart';
import '../../domain/repositories/parent_dashboard_repository.dart';
import '../datasources/parent_dashboard_local_data_source.dart';
import '../datasources/parent_dashboard_remote_data_source.dart';
import '../datasources/parent_link_remote_data_source.dart';
import '../mappers/parent_dashboard_mapper.dart';

class ParentDashboardRepositoryImpl implements ParentDashboardRepository {
  const ParentDashboardRepositoryImpl({
    required ParentDashboardLocalDataSource localDataSource,
    required ParentDashboardRemoteDataSource remoteDataSource,
    required ParentLinkRemoteDataSource parentLinkRemoteDataSource,
  }) : _localDataSource = localDataSource,
       _remoteDataSource = remoteDataSource,
       _parentLinkRemoteDataSource = parentLinkRemoteDataSource;

  final ParentDashboardLocalDataSource _localDataSource;
  final ParentDashboardRemoteDataSource _remoteDataSource;
  final ParentLinkRemoteDataSource _parentLinkRemoteDataSource;

  @override
  Future<void> updateMedicalNote({
    required String rosterStudentId,
    required String? note,
    required String severity,
  }) {
    return _remoteDataSource.updateMedicalNote(
      rosterStudentId: rosterStudentId,
      note: note,
      severity: severity,
    );
  }

  @override
  Future<ParentDashboardData> getDashboard({
    String? selectedRosterStudentId,
    String? selectedTourId,
  }) async {
    // These sources do not depend on one another. Start both before awaiting
    // either so the first home render is not the sum of both request times.
    final baseFuture = _localDataSource.getDashboard();
    final pendingTripLinksFuture = _loadPendingTripLinks();
    final base = await baseFuture;
    final pendingTripLinks = await pendingTripLinksFuture;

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
          pendingTripLinks: pendingTripLinks,
          isAccompanyingParent: false,
          schoolAllowsWelfareNote: false,
        );
      }

      final selectedChild = children.firstWhere(
        (child) => child.rosterStudentId == selectedRosterStudentId,
        orElse: () => children.first,
      );
      // The child is the only prerequisite; all following calls are
      // independent and may run concurrently.
      final currentTourFuture = _remoteDataSource.getCurrentTour(
        rosterStudentId: selectedChild.rosterStudentId,
        tourId: selectedTourId,
      );
      final historyFuture = _loadTourHistory(selectedChild.rosterStudentId);
      final currentTour = await currentTourFuture;
      var history = await historyFuture;

      // Grace window: linked child still has plan id after COMPLETED but history may lag.
      final planId = selectedChild.operationPlanId?.trim();
      if (currentTour == null &&
          planId != null &&
          planId.isNotEmpty &&
          !history.any((h) => h.tourId == planId)) {
        history = [
          ParentPostTourHistory(
            tourId: planId,
            tourName: selectedChild.tourName?.trim().isNotEmpty == true
                ? selectedChild.tourName!.trim()
                : 'Chuyến tham quan vừa kết thúc',
            dateLabel: '—',
            retentionLabel: 'Trong thời hạn xem lại sau tour',
            attendanceSummary: '—',
            incidentSummary: '—',
            mediaSummary: '—',
            canSubmitFeedback: true,
          ),
          ...history,
        ];
      }

      final mappedChildren =
          children.map(ParentDashboardMapper.mapChild).toList();
      return ParentDashboardMapper.mergeRemote(
        base: base,
        child: selectedChild,
        children: mappedChildren,
        currentTour: currentTour,
        postTourHistory: history,
      ).copyWith(
        pendingTripLinks: _pendingExcludingLinkedPlans(
          pendingTripLinks,
          mappedChildren,
        ),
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
        pendingTripLinks: pendingTripLinks,
        isAccompanyingParent: false,
        schoolAllowsWelfareNote: false,
      );
    }
  }

  Future<List<ParentPendingTripLink>> _loadPendingTripLinks() async {
    try {
      final candidates = await _parentLinkRemoteDataSource
          .getTripLinkCandidates();
      return candidates
          .map(
            (item) => ParentPendingTripLink(
              operationPlanId: item.operationPlanId,
              bookingId: item.bookingId,
              schoolName: item.schoolName,
              tourName: item.tourName,
              tourDate: item.tourDate,
              parentPhoneMasked: item.parentPhoneMasked,
              pendingStudentCount: item.pendingStudentCount,
              linkAllowed: item.linkAllowed,
              blockingReason: item.blockingReason,
            ),
          )
          .toList();
    } catch (_) {
      return const [];
    }
  }

  /// Once the parent already has an ACTIVE trip link on a plan, hide that plan
  /// from the dashboard "chờ liên kết" strip so they are not asked to pick it
  /// again. Remaining siblings on the same tour can still be linked via the
  /// general "Liên kết học sinh" action (raw candidates API).
  List<ParentPendingTripLink> _pendingExcludingLinkedPlans(
    List<ParentPendingTripLink> pending,
    List<ParentChildSummary> children,
  ) {
    if (pending.isEmpty || children.isEmpty) return pending;
    final linkedPlanIds = children
        .map((child) => child.operationPlanId?.trim())
        .whereType<String>()
        .where((id) => id.isNotEmpty)
        .toSet();
    if (linkedPlanIds.isEmpty) return pending;
    return pending
        .where((item) => !linkedPlanIds.contains(item.operationPlanId))
        .toList();
  }

  Future<List<ParentPostTourHistory>> _loadTourHistory(
    String rosterStudentId,
  ) async {
    try {
      final rawHistory = await _remoteDataSource.getTourHistory(
        rosterStudentId: rosterStudentId,
      );
      return rawHistory
          .map(ParentDashboardMapper.mapTourHistoryRow)
          .where((item) => item.tourId.isNotEmpty)
          .toList();
    } on Object {
      return const [];
    }
  }
}
