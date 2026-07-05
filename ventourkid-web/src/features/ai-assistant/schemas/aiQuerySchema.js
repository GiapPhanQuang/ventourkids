import { z } from 'zod'

import { AI_QUESTION_MAX_LENGTH } from '../types/aiAssistant.types'

export const aiQuerySchema = z.object({
  question: z
    .string()
    .trim()
    .min(1, 'Vui lòng nhập câu hỏi.')
    .max(AI_QUESTION_MAX_LENGTH, `Câu hỏi không được vượt quá ${AI_QUESTION_MAX_LENGTH} ký tự.`),
})
