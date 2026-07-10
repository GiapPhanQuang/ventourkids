import 'package:flutter/material.dart';

import '../../../../shared/theme/app_theme.dart';
import '../../../../shared/widgets/app_empty_view.dart';

class ToursPage extends StatelessWidget {
  const ToursPage({super.key});

  @override
  Widget build(BuildContext context) {
    return const Scaffold(
      backgroundColor: AppTheme.surfaceLight,
      appBar: _ToursAppBar(),
      body: AppEmptyView(
        title: 'Chưa có chuyến đi',
        description: 'Dữ liệu chuyến đi sẽ hiển thị sau khi tích hợp API.',
      ),
    );
  }
}

class _ToursAppBar extends StatelessWidget implements PreferredSizeWidget {
  const _ToursAppBar();

  @override
  Size get preferredSize => const Size.fromHeight(kToolbarHeight);

  @override
  Widget build(BuildContext context) {
    return AppBar(title: const Text('Chuyến đi'));
  }
}
