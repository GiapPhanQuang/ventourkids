import '../../domain/entities/parent_dashboard.dart';
import '../../domain/repositories/parent_dashboard_repository.dart';
import '../datasources/parent_dashboard_local_data_source.dart';

class ParentDashboardRepositoryImpl implements ParentDashboardRepository {
  const ParentDashboardRepositoryImpl(this._localDataSource);

  final ParentDashboardLocalDataSource _localDataSource;

  @override
  Future<ParentDashboardData> getDashboard() {
    return _localDataSource.getDashboard();
  }
}
