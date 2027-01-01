import type { QuestionAnswer, QuestionDetail, QuestionStatus, QuestionType } from '@/types/api'

export const QUESTION_TYPE_OPTIONS: Array<{ value: QuestionType; label: string }> = [
  { value: 'SINGLE_CHOICE', label: '单选题' },
  { value: 'MULTIPLE_CHOICE', label: '多选题' },
  { value: 'TRUE_FALSE', label: '判断题' },
  { value: 'FILL_BLANK', label: '填空题' },
  { value: 'SHORT_ANSWER', label: '解答题' },
]

export const QUESTION_STATUS_OPTIONS: Array<{ value: QuestionStatus; label: string }> = [
  { value: 'DRAFT', label: '草稿' },
  { value: 'PUBLISHED', label: '已发布' },
  { value: 'ARCHIVED', label: '已归档' },
]

export function questionTypeLabel(type: string | undefined | null): string {
  return QUESTION_TYPE_OPTIONS.find((item) => item.value === type)?.label ?? type ?? '—'
}

export function questionStatusLabel(status: string | undefined | null): string {
  return QUESTION_STATUS_OPTIONS.find((item) => item.value === status)?.label ?? status ?? '—'
}

export function questionStatusTagType(
  status: string | undefined | null,
): 'success' | 'info' | 'warning' | 'danger' {
  if (status === 'PUBLISHED') {
    return 'success'
  }
  if (status === 'ARCHIVED') {
    return 'warning'
  }
  return 'info'
}

export function isChoiceType(type: string | undefined | null): boolean {
  return type === 'SINGLE_CHOICE' || type === 'MULTIPLE_CHOICE'
}

function asStringArray(value: unknown): string[] {
  if (!Array.isArray(value)) {
    return []
  }
  return value
    .filter((item): item is string => typeof item === 'string')
    .map((item) => item.trim())
    .filter(Boolean)
}

function asStringMatrix(value: unknown): string[][] {
  if (!Array.isArray(value)) {
    return []
  }
  return value
    .filter((item): item is unknown[] => Array.isArray(item))
    .map((row) => asStringArray(row))
}

/**
 * 将结构化答案格式化为教师端可读文本（题库详情与作业批改共用）。
 */
export function formatAnswerContent(
  questionType: string | undefined | null,
  answer: QuestionAnswer | null | undefined,
): string {
  if (!answer) {
    return '—'
  }
  const data = answer.answerData ?? {}
  switch (questionType) {
    case 'SINGLE_CHOICE':
    case 'MULTIPLE_CHOICE': {
      const keys = asStringArray(data.correctOptionKeys)
      return keys.length ? keys.join('、') : '—'
    }
    case 'TRUE_FALSE': {
      if (typeof data.value === 'boolean') {
        return data.value ? '正确（true）' : '错误（false）'
      }
      return '—'
    }
    case 'FILL_BLANK': {
      const blanks = asStringMatrix(data.blanks)
      if (!blanks.length) {
        return '—'
      }
      return blanks
        .map((accepted, index) => `第 ${index + 1} 空：${accepted.join(' / ') || '—'}`)
        .join('；')
    }
    case 'SHORT_ANSWER': {
      return answer.referenceAnswer?.trim() || '—'
    }
    default:
      return '—'
  }
}

export function scoringPointsOf(detail: QuestionDetail): string[] {
  return asStringArray(detail.answer?.answerData?.scoringPoints)
}

/**
 * 将结构化答案格式化为教师端可读文本。
 */
export function formatAnswerSummary(detail: QuestionDetail): string {
  return formatAnswerContent(detail.questionType, detail.answer)
}
