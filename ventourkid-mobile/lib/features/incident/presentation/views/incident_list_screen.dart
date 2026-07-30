import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../app/providers.dart';
import '../../../../shared/widgets/app_back_leading.dart';
import '../../domain/entities/incident_status.dart';
import '../widgets/incident_card.dart';

/// Screen 3.2.43 — Incident Management (Guide/Teacher list view).
class IncidentListScreen extends ConsumerStatefulWidget {
  const IncidentListScreen({super.key, required this.tourId});

  final String tourId;

  @override
  ConsumerState<IncidentListScreen> createState() => _IncidentListScreenState();
}

class _IncidentListScreenState extends ConsumerState<IncidentListScreen>
    with SingleTickerProviderStateMixin {
  late TabController _tabController;

  static const _tabs = [
    (label: 'Tất cả', status: null),
    (label: 'Mới', status: IncidentStatus.open),
    (label: 'Đang xử lý', status: IncidentStatus.acknowledged),
    (label: 'Leo thang', status: IncidentStatus.escalated),
    (label: 'Đã giải quyết', status: IncidentStatus.resolved),
  ];

  @override
  void initState() {
    super.initState();
    _tabController = TabController(length: _tabs.length, vsync: this);
    WidgetsBinding.instance.addPostFrameCallback((_) => _loadIncidents());
  }

  Future<void> _loadIncidents() async {
    if (widget.tourId.isEmpty) return;
    await ref
        .read(incidentViewModelProvider.notifier)
        .loadIncidentsByTour(widget.tourId);
  }

  @override
  void dispose() {
    _tabController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: const Color(0xFF0F1117),
      appBar: AppBar(
        leading: buildAppBackLeading(context, color: Colors.white),
        backgroundColor: const Color(0xFF1A1D27),
        title: const Text(
          'Quản lý sự cố',
          style: TextStyle(color: Colors.white, fontWeight: FontWeight.bold),
        ),
        iconTheme: const IconThemeData(color: Colors.white),
        bottom: TabBar(
          controller: _tabController,
          isScrollable: true,
          labelColor: const Color(0xFF7C3AED),
          unselectedLabelColor: Colors.grey,
          indicatorColor: const Color(0xFF7C3AED),
          tabs: _tabs
              .map(
                (t) => Tab(
                  child: Text(t.label, style: const TextStyle(fontSize: 13)),
                ),
              )
              .toList(),
        ),
      ),
      body: widget.tourId.isEmpty
          ? const Center(
              child: Text(
                'Không xác định được tour hiện tại.',
                style: TextStyle(color: Colors.white54),
              ),
            )
          : TabBarView(
              controller: _tabController,
              children: _tabs
                  .map(
                    (t) => _IncidentTabBody(
                      statusFilter: t.status,
                      onRefresh: _loadIncidents,
                    ),
                  )
                  .toList(),
            ),
      floatingActionButton: widget.tourId.isEmpty
          ? null
          : FloatingActionButton.extended(
              onPressed: () =>
                  context.push('/incident/create?tourId=${widget.tourId}'),
              backgroundColor: const Color(0xFF7C3AED),
              icon: const Icon(Icons.add_alert_rounded, color: Colors.white),
              label: const Text(
                'Báo cáo sự cố',
                style: TextStyle(
                  color: Colors.white,
                  fontWeight: FontWeight.bold,
                ),
              ),
            ),
    );
  }
}

class _IncidentTabBody extends ConsumerWidget {
  const _IncidentTabBody({required this.statusFilter, required this.onRefresh});

  final IncidentStatus? statusFilter;
  final Future<void> Function() onRefresh;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final state = ref.watch(incidentViewModelProvider);

    if (state.isLoadingList && state.incidents.isEmpty) {
      return const Center(
        child: CircularProgressIndicator(color: Color(0xFF7C3AED)),
      );
    }

    if (state.errorMessage != null && state.incidents.isEmpty) {
      return Center(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Text(
                state.errorMessage!,
                textAlign: TextAlign.center,
                style: const TextStyle(color: Colors.white70),
              ),
              const SizedBox(height: 16),
              ElevatedButton(
                onPressed: onRefresh,
                style: ElevatedButton.styleFrom(
                  backgroundColor: const Color(0xFF7C3AED),
                ),
                child: const Text('Thử lại'),
              ),
            ],
          ),
        ),
      );
    }

    final incidents = statusFilter == null
        ? state.incidents
        : state.incidents
              .where((incident) => incident.status == statusFilter)
              .toList();

    if (incidents.isEmpty) {
      return RefreshIndicator(
        onRefresh: onRefresh,
        color: const Color(0xFF7C3AED),
        child: ListView(
          physics: const AlwaysScrollableScrollPhysics(),
          children: const [
            SizedBox(height: 120),
            Center(
              child: Text(
                'Chưa có sự cố nào trong mục này.',
                style: TextStyle(color: Colors.white54),
              ),
            ),
          ],
        ),
      );
    }

    return RefreshIndicator(
      onRefresh: onRefresh,
      color: const Color(0xFF7C3AED),
      child: ListView.builder(
        physics: const AlwaysScrollableScrollPhysics(),
        padding: const EdgeInsets.all(16),
        itemCount: incidents.length,
        itemBuilder: (context, index) =>
            IncidentCard(incident: incidents[index]),
      ),
    );
  }
}
