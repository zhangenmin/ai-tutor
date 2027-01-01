import { request } from './http'
import type {
  HomeworkCreatePayload,
  HomeworkDetail,
  HomeworkGradePayload,
  HomeworkListItem,
  HomeworkQuery,
  HomeworkQuestionOption,
  HomeworkSubmissionDetail,
  HomeworkSubmissionListItem,
  HomeworkSubmissionQuery,
  HomeworkUpdatePayload,
  PageResponse,
} from '@/types/api'

/**
 * 教师端作业管理与人工批改接口：租户由后端从 JWT 认证上下文解析，前端不传 tenant_id。
 * 仅 TENANT_ADMIN / TEACHER 可访问，响应包含参考答案与解析，禁止用于学生端。
 */
export function fetchHomeworks(query: HomeworkQuery) {
  return request<PageResponse<HomeworkListItem>>({
    url: '/homeworks',
    method: 'GET',
    params: {
      page: query.page,
      size: query.size,
      keyword: query.keyword || undefined,
      subjectId: query.subjectId,
      status: query.status || undefined,
    },
  })
}

export function fetchHomeworkQuestionOptions(subjectId: number, keyword?: string) {
  return request<HomeworkQuestionOption[]>({
    url: '/homeworks/question-options',
    method: 'GET',
    params: {
      subjectId,
      keyword: keyword || undefined,
    },
  })
}

export function fetchHomework(id: number) {
  return request<HomeworkDetail>({
    url: `/homeworks/${id}`,
    method: 'GET',
  })
}

export function createHomework(payload: HomeworkCreatePayload) {
  return request<HomeworkDetail>({
    url: '/homeworks',
    method: 'POST',
    data: payload,
  })
}

export function updateHomework(id: number, payload: HomeworkUpdatePayload) {
  return request<HomeworkDetail>({
    url: `/homeworks/${id}`,
    method: 'PUT',
    data: payload,
  })
}

export function publishHomework(id: number) {
  return request<HomeworkDetail>({
    url: `/homeworks/${id}/publish`,
    method: 'POST',
  })
}

export function closeHomework(id: number) {
  return request<HomeworkDetail>({
    url: `/homeworks/${id}/close`,
    method: 'POST',
  })
}

export function deleteHomework(id: number) {
  return request<void>({
    url: `/homeworks/${id}`,
    method: 'DELETE',
  })
}

export function fetchHomeworkSubmissions(homeworkId: number, query: HomeworkSubmissionQuery) {
  return request<PageResponse<HomeworkSubmissionListItem>>({
    url: `/homeworks/${homeworkId}/submissions`,
    method: 'GET',
    params: {
      page: query.page,
      size: query.size,
      status: query.status || undefined,
      studentKeyword: query.studentKeyword || undefined,
    },
  })
}

export function fetchHomeworkSubmission(homeworkId: number, submissionId: number) {
  return request<HomeworkSubmissionDetail>({
    url: `/homeworks/${homeworkId}/submissions/${submissionId}`,
    method: 'GET',
  })
}

export function gradeHomeworkSubmission(
  homeworkId: number,
  submissionId: number,
  payload: HomeworkGradePayload,
) {
  return request<HomeworkSubmissionDetail>({
    url: `/homeworks/${homeworkId}/submissions/${submissionId}/grade`,
    method: 'POST',
    data: payload,
  })
}
