import type { EducationStage } from '@/types/api'

export interface StageOption {
  value: EducationStage
  label: string
  minGrade: number
  maxGrade: number
}

export const STAGE_OPTIONS: StageOption[] = [
  { value: 'PRIMARY', label: '小学', minGrade: 1, maxGrade: 6 },
  { value: 'JUNIOR', label: '初中', minGrade: 7, maxGrade: 9 },
  { value: 'SENIOR', label: '高中', minGrade: 10, maxGrade: 12 },
]

const GRADE_LABELS: Record<number, string> = {
  1: '一年级',
  2: '二年级',
  3: '三年级',
  4: '四年级',
  5: '五年级',
  6: '六年级',
  7: '初一',
  8: '初二',
  9: '初三',
  10: '高一',
  11: '高二',
  12: '高三',
}

export interface GradeOption {
  value: number
  label: string
}

export const GRADE_OPTIONS: GradeOption[] = Array.from({ length: 12 }, (_, index) => {
  const value = index + 1
  return { value, label: GRADE_LABELS[value] }
})

export const DIFFICULTY_OPTIONS = [
  { value: 1, label: '入门' },
  { value: 2, label: '基础' },
  { value: 3, label: '中等' },
  { value: 4, label: '较难' },
  { value: 5, label: '挑战' },
]

export function stageLabel(stage: string | undefined): string {
  return STAGE_OPTIONS.find((item) => item.value === stage)?.label ?? stage ?? '—'
}

export function stageOption(stage: string): StageOption | undefined {
  return STAGE_OPTIONS.find((item) => item.value === stage)
}

export function gradeLabel(grade: number | undefined | null): string {
  if (grade === null || grade === undefined) {
    return '—'
  }
  return GRADE_LABELS[grade] ?? `${grade} 年级`
}

export function gradeRangeLabel(gradeMin: number | undefined, gradeMax: number | undefined): string {
  if (gradeMin === undefined || gradeMax === undefined) {
    return '—'
  }
  if (gradeMin === gradeMax) {
    return gradeLabel(gradeMin)
  }
  return `${gradeLabel(gradeMin)} ~ ${gradeLabel(gradeMax)}`
}

export function difficultyLabel(difficulty: number | undefined): string {
  return DIFFICULTY_OPTIONS.find((item) => item.value === difficulty)?.label ?? '—'
}

export function difficultyTagType(difficulty: number | undefined): 'success' | 'info' | 'warning' | 'danger' {
  if (difficulty === 1) {
    return 'success'
  }
  if (difficulty === 2) {
    return 'info'
  }
  if (difficulty === 3) {
    return 'warning'
  }
  return 'danger'
}
