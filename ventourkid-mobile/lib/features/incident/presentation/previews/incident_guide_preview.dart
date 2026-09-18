import 'package:flutter/material.dart';
import 'package:ventourkid_mobile/features/incident/domain/entities/incident_severity.dart';
import 'package:ventourkid_mobile/features/incident/presentation/widgets/incident_classification_guide_sheet.dart';
import 'package:ventourkid_mobile/shared/theme/app_theme.dart';

/// Preview only — no login, Firebase, or API.
///
/// flutter run -t lib/features/incident/presentation/previews/incident_guide_preview.dart -d chrome
void main() {
  runApp(const IncidentGuidePreviewApp());
}

class IncidentGuidePreviewApp extends StatelessWidget {
  const IncidentGuidePreviewApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      debugShowCheckedModeBanner: false,
      theme: AppTheme.light,
      home: const _PreviewScreen(),
    );
  }
}

class _PreviewScreen extends StatefulWidget {
  const _PreviewScreen();

  @override
  State<_PreviewScreen> createState() => _PreviewScreenState();
}

class _PreviewScreenState extends State<_PreviewScreen> {
  IncidentSeverity _severity = IncidentSeverity.high;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      IncidentClassificationGuideSheet.show(context);
    });
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppTheme.surfaceLight,
      appBar: AppBar(
        title: const Text('Báo cáo sự cố'),
        actions: const [IncidentClassificationHelpButton()],
      ),
      body: ListView(
        padding: const EdgeInsets.all(20),
        children: [
          Text(
            'Preview — bấm ? trên AppBar hoặc cạnh mức độ. Sheet mở sẵn lúc vào.',
            style: Theme.of(context).textTheme.bodySmall?.copyWith(
              color: AppTheme.onSurfaceVariant,
            ),
          ),
          const SizedBox(height: 20),
          Text(
            'Loại sự cố *',
            style: Theme.of(context).textTheme.labelLarge?.copyWith(
              color: AppTheme.onSurfaceVariant,
            ),
          ),
          const SizedBox(height: 8),
          Container(
            padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 14),
            decoration: BoxDecoration(
              color: Colors.white,
              borderRadius: BorderRadius.circular(AppTheme.radiusMd),
              border: Border.all(color: AppTheme.neutral200),
            ),
            child: const Text('Y tế'),
          ),
          const SizedBox(height: 16),
          Row(
            children: [
              Expanded(
                child: Text(
                  'Mức độ nghiêm trọng *',
                  style: Theme.of(context).textTheme.labelLarge?.copyWith(
                    color: AppTheme.onSurfaceVariant,
                  ),
                ),
              ),
              const IncidentClassificationHelpButton(compact: true),
            ],
          ),
          const SizedBox(height: 8),
          Row(
            children: IncidentSeverity.selectableOnCreate.map((severity) {
              final selected = severity == _severity;
              return Expanded(
                child: Padding(
                  padding: const EdgeInsets.only(right: 8),
                  child: GestureDetector(
                    onTap: () => setState(() => _severity = severity),
                    child: Container(
                      padding: const EdgeInsets.symmetric(vertical: 10),
                      decoration: BoxDecoration(
                        color: selected
                            ? severity.color.withValues(alpha: 0.14)
                            : AppTheme.surfaceLow,
                        borderRadius: BorderRadius.circular(AppTheme.radiusSm),
                        border: Border.all(
                          color: selected ? severity.color : AppTheme.neutral200,
                          width: 1.5,
                        ),
                      ),
                      child: Center(
                        child: Text(
                          severity.label,
                          style: Theme.of(context).textTheme.labelMedium
                              ?.copyWith(
                                color: selected
                                    ? severity.color
                                    : AppTheme.onSurfaceVariant,
                                fontWeight: selected
                                    ? FontWeight.bold
                                    : FontWeight.normal,
                              ),
                        ),
                      ),
                    ),
                  ),
                ),
              );
            }).toList(),
          ),
        ],
      ),
    );
  }
}
