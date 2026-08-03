import 'package:flutter/material.dart';

import '../../../../shared/theme/app_theme.dart';
import '../../../../shared/widgets/app_back_leading.dart';
import '../../../../shared/widgets/parent_ui.dart';
import '../../domain/entities/parent_dashboard.dart';
import '../utils/parent_quick_action_ui.dart';

/// Full list of parent quick actions — opened from "Xem thêm".
class ParentMoreActionsPage extends StatelessWidget {
  const ParentMoreActionsPage({
    required this.actions,
    required this.onPressed,
    super.key,
  });

  final List<ParentQuickAction> actions;
  final ValueChanged<ParentQuickAction> onPressed;

  @override
  Widget build(BuildContext context) {
    return ParentPageScaffold(
      title: 'Tất cả thao tác',
      leading: buildAppBackLeading(context),
      body: ListView(
        padding: const EdgeInsets.fromLTRB(16, 16, 16, 32),
        children: [
          const ParentSectionHeader(
            title: 'Truy cập đầy đủ',
            subtitle: 'Chọn thao tác để mở nhanh từ khu vực phụ huynh.',
          ),
          const SizedBox(height: 16),
          ...actions.map(
            (action) => Padding(
              padding: const EdgeInsets.only(bottom: 10),
              child: ParentListTileCard(
                title: action.label,
                subtitle: parentQuickActionSubtitle(action.kind),
                leading: ParentIconWell(
                  icon: parentQuickActionIcon(action.kind),
                ),
                trailing: const Icon(
                  Icons.chevron_right_rounded,
                  color: AppTheme.primary,
                ),
                onTap: () => onPressed(action),
              ),
            ),
          ),
        ],
      ),
    );
  }
}
