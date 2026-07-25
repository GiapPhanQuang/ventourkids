import { z } from 'zod'
import { IncidentSeverity } from '../types/incident.types'

/**
 * Validation schema for escalating an incident (UC-INC-04, BR-102).
 */
export const escalateIncidentSchema = z.object({
  newSeverity: z.enum([
    IncidentSeverity.LOW,
    IncidentSeverity.MEDIUM,
    IncidentSeverity.HIGH,
    IncidentSeverity.CRITICAL,
  ], { required_error: 'Vui lòng chọn mức độ leo thang' }),
  reason: z
    .string({ required_error: 'Vui lòng nhập lý do leo thang' })
    .min(10, 'Lý do phải có ít nhất 10 ký tự')
    .max(1000, 'Lý do không được vượt quá 1000 ký tự'),
})

/**
 * Validation schema for resolving an incident (UC-INC-05, BR-105).
 */
export const resolveIncidentSchema = z.object({
  resolutionNote: z
    .string({ required_error: 'Vui lòng nhập ghi chú giải quyết' })
    .min(20, 'Ghi chú giải quyết phải có ít nhất 20 ký tự')
    .max(3000, 'Ghi chú không được vượt quá 3000 ký tự'),
})
