import 'package:flutter/material.dart';

import '../../../shared/widgets/app_empty_view.dart';

class ToursPage extends StatelessWidget {
  const ToursPage({super.key});

  @override
  Widget build(BuildContext context) {
    return const Scaffold(
      appBar: _ToursAppBar(),
      body: AppEmptyView(
        title: 'No tours loaded',
        description: 'Tour data will appear after API integration.',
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
    return AppBar(title: const Text('Tours'));
  }
}
