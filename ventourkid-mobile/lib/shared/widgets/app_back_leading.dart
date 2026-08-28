import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../app/providers.dart';
import '../../features/auth/domain/mobile_roles.dart';

Widget? buildAppBackLeading(
  BuildContext context, {
  String? fallbackRoute,
  Color? color,
}) {
  final canPop = context.canPop() || Navigator.of(context).canPop();
  if (!canPop && (fallbackRoute == null || fallbackRoute.isEmpty)) {
    return null;
  }
  return AppBackLeading(fallbackRoute: fallbackRoute, color: color);
}

class AppBackLeading extends StatelessWidget {
  const AppBackLeading({super.key, this.fallbackRoute, this.color});

  final String? fallbackRoute;
  final Color? color;

  @override
  Widget build(BuildContext context) {
    return IconButton(
      tooltip: 'Quay lại',
      icon: const Icon(Icons.arrow_back_rounded),
      color: color,
      onPressed: () {
        if (context.canPop()) {
          context.pop();
          return;
        }
        final navigator = Navigator.of(context);
        if (navigator.canPop()) {
          navigator.pop();
          return;
        }
        final route = fallbackRoute;
        if (route != null && route.isNotEmpty) {
          context.go(route);
        }
      },
    );
  }
}

/// Back control for shared screens. Pops when possible; otherwise returns to
/// the signed-in role home (HDV / GV / phụ huynh) instead of a hardcoded parent
/// dashboard.
class RoleHomeBackLeading extends ConsumerStatefulWidget {
  const RoleHomeBackLeading({super.key, this.color});

  final Color? color;

  @override
  ConsumerState<RoleHomeBackLeading> createState() =>
      _RoleHomeBackLeadingState();
}

class _RoleHomeBackLeadingState extends ConsumerState<RoleHomeBackLeading> {
  String? _role;
  bool _roleLoaded = false;

  @override
  void initState() {
    super.initState();
    _loadRole();
  }

  Future<void> _loadRole() async {
    final role = await ref.read(routeGuardsProvider).userRole;
    if (!mounted) return;
    setState(() {
      _role = role;
      _roleLoaded = true;
    });
  }

  @override
  Widget build(BuildContext context) {
    return AppBackLeading(
      fallbackRoute: _roleLoaded ? homePathForMobileRole(_role) : null,
      color: widget.color,
    );
  }
}
