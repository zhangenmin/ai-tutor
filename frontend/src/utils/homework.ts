import type {
  HomeworkStatus,
  SubmissionStatus,
} from '@/types/api'

export const HOMEWORK_STATUS_OPTIONS: Array<{ value: HomeworkStatus; label: string }> = [
  { value: 'DRAFT', label: '草稿' },
  { value: 'PUBLISHED', label: '已发布' },
  { value: 'CLOSED', label: '已关闭' },
]

export const SUBMISSION_STATUS_OPTIONS: Array<{ value: SubmissionStatus; label: string }> = [
  { value: 'PENDING_SUBMIT', label: '待提交' },
  { value: 'PENDING_GRADE', label: '待批改' },
  { value: 'GRADED', label: '已批改' },
]

export function homeworkStatusLabel(status: string | undefined | null): string {
  return HOMEWORK_STATUS_OPTIONS.find((item) => item.value === status)?.label ?? status ?? '—'
}

export function homeworkStatusTagType(
  status: string | undefined | null,
): 'success' | 'info' | 'warning' | 'danger' {
  if (status === 'PUBLISHED') {
    return 'success'
  }
  if (status === 'CLOSED') {
    return 'warning'
  }
  return 'info'
}

export function submissionStatusLabel(status: string | undefined | null): string {
  return SUBMISSION_STATUS_OPTIONS.find((item) => item.value === status)?.label ?? status ?? '—'
}

export function submissionStatusTagType(
  status: string | undefined | null,
): 'success' | 'info' | 'warning' | 'danger' {
  if (status === 'GRADED') {
    return 'success'
  }
  if (status === 'PENDING_GRADE') {
    return 'warning'
  }
  return 'info'
}

function pad(value: number): string {
  return String(value).padStart(2, '0')
}

/**
 * 将后端 UTC ISO 时间展示为浏览器本地时间 YYYY-MM-DD HH:mm。
 */
export function formatDateTime(value?: string | null): string {
  if (!value) {
    return '—'
  }
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) {
    return value.replace('T', ' ').slice(0, 16)
  }
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(
    date.getHours(),
  )}:${pad(date.getMinutes())}`
}

export function formatDueAt(value?: string | null): string {
  return value ? formatDateTime(value) : '不设截止时间'
}

export function formatStudentAnswer(content: string | null | undefined): string {
  const trimmed = content?.trim()
  return trimmed ? trimmed : '（未作答）'
}
