import 'package:flutter/material.dart';

import '../../../../shared/theme/app_theme.dart';
import '../../../../shared/widgets/app_back_leading.dart';
import '../../../../shared/widgets/parent_ui.dart';

class ToursPage extends StatelessWidget {
  const ToursPage({super.key});

  @override
  Widget build(BuildContext context) {
    return ParentPageScaffold(
      title: 'Chuyến đi',
      leading: buildAppBackLeading(context),
      body: const Padding(
        padding: EdgeInsets.all(AppTheme.spaceLg),
        child: Center(
          child: ParentEmptyState(
            icon: Icons.route_outlined,
            title: 'Chưa có chuyến đi',
            description:
                'Thông tin tour sẽ hiển thị khi nhà trường gán học sinh vào chuyến đi đang hoạt động.',
          ),
        ),
      ),
    );
  }
}
