import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/error/app_failure.dart';
import '../../domain/repositories/livestream_repository.dart';
import 'livestream_view_state.dart';

class LivestreamViewModel extends StateNotifier<LivestreamViewState> {
  LivestreamViewModel(this._repository) : super(const LivestreamViewState());

  final LivestreamRepository _repository;

  Future<bool> startLivestream(String tourId) async {
    state = state.copyWith(isLoading: true, errorMessage: null);
    try {
      final token = await _repository.startLivestream(tourId: tourId);
      state = state.copyWith(isLoading: false, token: token, isLive: true);
      return true;
    } on AppFailure catch (e) {
      state = state.copyWith(isLoading: false, errorMessage: e.message);
      return false;
    } catch (e) {
      state = state.copyWith(isLoading: false, errorMessage: e.toString());
      return false;
    }
  }

  Future<bool> stopLivestream(String tourId) async {
    state = state.copyWith(isLoading: true, errorMessage: null);
    try {
      await _repository.stopLivestream(tourId: tourId);
      state = state.copyWith(isLoading: false, isLive: false, token: null);
      return true;
    } on AppFailure catch (e) {
      state = state.copyWith(isLoading: false, errorMessage: e.message);
      return false;
    } catch (e) {
      state = state.copyWith(isLoading: false, errorMessage: e.toString());
      return false;
    }
  }
}
