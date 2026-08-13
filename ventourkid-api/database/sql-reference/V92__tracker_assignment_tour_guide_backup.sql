-- GPS dự phòng được bàn giao cho HDV dùng lại tracker_assignments; không tạo bảng mới.
ALTER TABLE public.tracker_assignments
  DROP CONSTRAINT IF EXISTS ck_tracker_assignment_concrete_target;

ALTER TABLE public.tracker_assignments
  DROP CONSTRAINT IF EXISTS tracker_assignments_target_type_check;

ALTER TABLE public.tracker_assignments
  ADD CONSTRAINT tracker_assignments_target_type_check
  CHECK (target_type IN ('VEHICLE', 'SELECTED_STUDENT', 'GROUP', 'TOUR_GUIDE_BACKUP'));

ALTER TABLE public.tracker_assignments
  ADD CONSTRAINT ck_tracker_assignment_concrete_target
  CHECK (
    (target_type = 'VEHICLE' AND operation_vehicle_id IS NOT NULL AND roster_student_id IS NULL)
    OR (target_type = 'SELECTED_STUDENT' AND operation_vehicle_id IS NULL AND roster_student_id IS NOT NULL)
    OR (target_type = 'GROUP' AND operation_vehicle_id IS NULL AND roster_student_id IS NULL)
    OR (target_type = 'TOUR_GUIDE_BACKUP' AND operation_plan_id IS NOT NULL AND target_id IS NOT NULL
        AND operation_vehicle_id IS NULL AND roster_student_id IS NULL)
  );
