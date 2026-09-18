import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:iconsax_flutter/iconsax_flutter.dart';

import '../../../../shared/theme/app_theme.dart';
import '../utils/dob_input_formatter.dart';

/// Masked `dd / mm / yyyy` field — slashes stay visible; only digits are typed.
class ParentLinkDobField extends StatefulWidget {
  const ParentLinkDobField({
    super.key,
    required this.controller,
    required this.enabled,
    required this.onChanged,
    required this.onPickFromCalendar,
    this.validator,
  });

  static const dayFieldKey = Key('parent-link-dob-day');
  static const monthFieldKey = Key('parent-link-dob-month');
  static const yearFieldKey = Key('parent-link-dob-year');

  final TextEditingController controller;
  final bool enabled;
  final ValueChanged<String> onChanged;
  final VoidCallback onPickFromCalendar;
  final FormFieldValidator<String>? validator;

  @override
  State<ParentLinkDobField> createState() => _ParentLinkDobFieldState();
}

class _ParentLinkDobFieldState extends State<ParentLinkDobField> {
  final _day = TextEditingController();
  final _month = TextEditingController();
  final _year = TextEditingController();
  final _dayFocus = FocusNode();
  final _monthFocus = FocusNode();
  final _yearFocus = FocusNode();
  bool _syncing = false;
  FormFieldState<String>? _formField;
  double _lastInset = 0;

  @override
  void initState() {
    super.initState();
    _applySegments(splitDobDisplay(widget.controller.text));
    widget.controller.addListener(_onParentController);
    _dayFocus.addListener(_onFocusChange);
    _monthFocus.addListener(_onFocusChange);
    _yearFocus.addListener(_onFocusChange);
    _dayFocus.addListener(_padDayOnUnfocus);
    _monthFocus.addListener(_padMonthOnUnfocus);
  }

  @override
  void dispose() {
    widget.controller.removeListener(_onParentController);
    _dayFocus.removeListener(_onFocusChange);
    _monthFocus.removeListener(_onFocusChange);
    _yearFocus.removeListener(_onFocusChange);
    _dayFocus.removeListener(_padDayOnUnfocus);
    _monthFocus.removeListener(_padMonthOnUnfocus);
    _day.dispose();
    _month.dispose();
    _year.dispose();
    _dayFocus.dispose();
    _monthFocus.dispose();
    _yearFocus.dispose();
    super.dispose();
  }

  bool get _focused =>
      _dayFocus.hasFocus || _monthFocus.hasFocus || _yearFocus.hasFocus;

  void _onFocusChange() {
    if (!mounted) return;
    setState(() {});
    if (_focused) _ensureFieldVisible();
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    final inset = MediaQuery.viewInsetsOf(context).bottom;
    if (_focused && inset > _lastInset + 20) {
      _ensureFieldVisible();
    }
    _lastInset = inset;
  }

  void _ensureFieldVisible() {
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted || !_focused) return;
      if (Scrollable.maybeOf(context) == null) return;
      Scrollable.ensureVisible(
        context,
        alignment: 0.12,
        duration: const Duration(milliseconds: 200),
        curve: Curves.easeOut,
      );
    });
  }

  void _padDayOnUnfocus() {
    if (_dayFocus.hasFocus || _day.text.length != 1) return;
    _setText(_day, _day.text.padLeft(2, '0'));
    _emit();
  }

  void _padMonthOnUnfocus() {
    if (_monthFocus.hasFocus || _month.text.length != 1) return;
    _setText(_month, _month.text.padLeft(2, '0'));
    _emit();
  }

  void _onParentController() {
    if (_syncing) return;
    _applySegments(splitDobDisplay(widget.controller.text));
    _formField?.didChange(widget.controller.text);
  }

  void _applySegments(DobSegments segments) {
    _syncing = true;
    _setText(_day, segments.day);
    _setText(_month, segments.month);
    _setText(_year, segments.year);
    _syncing = false;
  }

  void _setText(TextEditingController controller, String text) {
    if (controller.text == text) return;
    controller.value = TextEditingValue(
      text: text,
      selection: TextSelection.collapsed(offset: text.length),
    );
  }

  void _emit() {
    final next = DobSegments(
      day: _day.text,
      month: _month.text,
      year: _year.text,
    ).composed;
    _syncing = true;
    widget.controller.value = TextEditingValue(
      text: next,
      selection: TextSelection.collapsed(offset: next.length),
    );
    _syncing = false;
    widget.onChanged(next);
    _formField?.didChange(next);
  }

  void _onDayChanged(String value) {
    if (_syncing) return;
    if (value.length > 2) {
      _distribute(value);
      return;
    }
    _emit();
    if (value.length == 2) _monthFocus.requestFocus();
  }

  void _onMonthChanged(String value) {
    if (_syncing) return;
    if (value.length > 2) {
      _distribute('${_day.text}$value');
      return;
    }
    _emit();
    if (value.length == 2) _yearFocus.requestFocus();
  }

  void _onYearChanged(String value) {
    if (_syncing) return;
    if (value.length > 4) {
      _distribute('${_day.text}${_month.text}$value');
      return;
    }
    _emit();
  }

  void _distribute(String digits) {
    final segments = splitDobDigits(digits);
    _applySegments(segments);
    _emit();
    if (segments.year.length == 4) {
      _yearFocus.requestFocus();
    } else if (segments.month.length == 2) {
      _yearFocus.requestFocus();
    } else if (segments.day.length == 2) {
      _monthFocus.requestFocus();
    }
  }

  void _focusFirstIncomplete() {
    if (!widget.enabled) return;
    if (_day.text.length < 2) {
      _dayFocus.requestFocus();
    } else if (_month.text.length < 2) {
      _monthFocus.requestFocus();
    } else {
      _yearFocus.requestFocus();
    }
  }

  KeyEventResult _backspaceToPrevious({
    required TextEditingController current,
    required TextEditingController previous,
    required FocusNode previousFocus,
  }) {
    if (current.text.isNotEmpty) return KeyEventResult.ignored;
    previousFocus.requestFocus();
    if (previous.text.isNotEmpty) {
      _setText(previous, previous.text.substring(0, previous.text.length - 1));
      _emit();
    }
    return KeyEventResult.handled;
  }

  @override
  Widget build(BuildContext context) {
    return FormField<String>(
      initialValue: widget.controller.text,
      validator: widget.validator,
      builder: (field) {
        _formField = field;
        return GestureDetector(
          onTap: _focusFirstIncomplete,
          child: InputDecorator(
            isFocused: _focused,
            isEmpty: _day.text.isEmpty && _month.text.isEmpty && _year.text.isEmpty,
            decoration: InputDecoration(
              labelText: 'Ngày sinh',
              floatingLabelBehavior: FloatingLabelBehavior.always,
              prefixIcon: const Icon(Iconsax.calendar),
              suffixIcon: IconButton(
                tooltip: 'Chọn từ lịch',
                onPressed: widget.enabled ? widget.onPickFromCalendar : null,
                icon: const Icon(Iconsax.calendar_edit),
              ),
              errorText: field.errorText,
            ),
            child: Row(
              children: [
                _DobSegment(
                  fieldKey: ParentLinkDobField.dayFieldKey,
                  controller: _day,
                  focusNode: _dayFocus,
                  hint: 'dd',
                  maxDigits: 8,
                  enabled: widget.enabled,
                  onChanged: _onDayChanged,
                ),
                const _DobSlash(),
                _DobSegment(
                  fieldKey: ParentLinkDobField.monthFieldKey,
                  controller: _month,
                  focusNode: _monthFocus,
                  hint: 'mm',
                  maxDigits: 8,
                  enabled: widget.enabled,
                  onChanged: _onMonthChanged,
                  onBackspaceAtStart: () => _backspaceToPrevious(
                    current: _month,
                    previous: _day,
                    previousFocus: _dayFocus,
                  ),
                ),
                const _DobSlash(),
                _DobSegment(
                  fieldKey: ParentLinkDobField.yearFieldKey,
                  controller: _year,
                  focusNode: _yearFocus,
                  hint: 'yyyy',
                  maxDigits: 8,
                  enabled: widget.enabled,
                  width: 52,
                  onChanged: _onYearChanged,
                  onBackspaceAtStart: () => _backspaceToPrevious(
                    current: _year,
                    previous: _month,
                    previousFocus: _monthFocus,
                  ),
                ),
              ],
            ),
          ),
        );
      },
    );
  }
}

class _DobSlash extends StatelessWidget {
  const _DobSlash();

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 2),
      child: Text(
        '/',
        style: Theme.of(context).textTheme.titleMedium?.copyWith(
          fontWeight: FontWeight.w700,
          color: AppTheme.neutral400,
        ),
      ),
    );
  }
}

class _DobSegment extends StatelessWidget {
  const _DobSegment({
    required this.fieldKey,
    required this.controller,
    required this.focusNode,
    required this.hint,
    required this.maxDigits,
    required this.enabled,
    required this.onChanged,
    this.onBackspaceAtStart,
    this.width = 32,
  });

  final Key fieldKey;
  final TextEditingController controller;
  final FocusNode focusNode;
  final String hint;
  final int maxDigits;
  final bool enabled;
  final double width;
  final ValueChanged<String> onChanged;
  final KeyEventResult Function()? onBackspaceAtStart;

  @override
  Widget build(BuildContext context) {
    final textStyle = Theme.of(context).textTheme.titleMedium?.copyWith(
      fontWeight: FontWeight.w700,
      height: 1.2,
    );
    return Focus(
      onKeyEvent: (node, event) {
        if (onBackspaceAtStart == null) return KeyEventResult.ignored;
        if (event is! KeyDownEvent) return KeyEventResult.ignored;
        if (event.logicalKey != LogicalKeyboardKey.backspace) {
          return KeyEventResult.ignored;
        }
        return onBackspaceAtStart!();
      },
      child: SizedBox(
        width: width,
        child: TextField(
          key: fieldKey,
          controller: controller,
          focusNode: focusNode,
          enabled: enabled,
          keyboardType: TextInputType.number,
          textAlign: TextAlign.center,
          style: textStyle,
          cursorColor: AppTheme.primary,
          scrollPadding: const EdgeInsets.fromLTRB(20, 20, 20, 140),
          inputFormatters: [
            FilteringTextInputFormatter.digitsOnly,
            LengthLimitingTextInputFormatter(maxDigits),
          ],
          decoration: InputDecoration(
            isDense: true,
            hintText: hint,
            hintStyle: textStyle?.copyWith(color: AppTheme.neutral400),
            border: InputBorder.none,
            enabledBorder: InputBorder.none,
            focusedBorder: InputBorder.none,
            disabledBorder: InputBorder.none,
            errorBorder: InputBorder.none,
            focusedErrorBorder: InputBorder.none,
            filled: false,
            fillColor: Colors.transparent,
            contentPadding: EdgeInsets.zero,
            counterText: '',
          ),
          onChanged: onChanged,
        ),
      ),
    );
  }
}
