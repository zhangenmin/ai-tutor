import { request } from './http'
import type {
  PageResponse,
  QuestionCreatePayload,
  QuestionDetail,
  QuestionListItem,
  QuestionQuery,
  QuestionUpdatePayload,
  QuestionVersionSummary,
} from '@/types/api'

/**
 * 教师端题库管理接口：租户由后端从 JWT 认证上下文解析，前端不传 tenant_id。
 * 仅 TENANT_ADMIN / TEACHER 可访问，响应包含答案与解析。
 */
export function fetchQuestions(query: QuestionQuery) {
  return request<PageResponse<QuestionListItem>>({
    url: '/questions',
    method: 'GET',
    params: {
      page: query.page,
      size: query.size,
      keyword: query.keyword || undefined,
      subjectId: query.subjectId,
      questionType: query.questionType || undefined,
      difficulty: query.difficulty,
      grade: query.grade,
      status: query.status || undefined,
      knowledgePointId: query.knowledgePointId,
    },
  })
}

export function fetchQuestion(id: number) {
  return request<QuestionDetail>({
    url: `/questions/${id}`,
    method: 'GET',
  })
}

export function createQuestion(payload: QuestionCreatePayload) {
  return request<QuestionDetail>({
    url: '/questions',
    method: 'POST',
    data: payload,
  })
}

export function updateQuestion(id: number, payload: QuestionUpdatePayload) {
  return request<QuestionDetail>({
    url: `/questions/${id}`,
    method: 'PUT',
    data: payload,
  })
}

export function publishQuestion(id: number) {
  return request<QuestionDetail>({
    url: `/questions/${id}/publish`,
    method: 'POST',
  })
}

export function archiveQuestion(id: number) {
  return request<QuestionDetail>({
    url: `/questions/${id}/archive`,
    method: 'POST',
  })
}

export function deleteQuestion(id: number) {
  return request<void>({
    url: `/questions/${id}`,
    method: 'DELETE',
  })
}

export function fetchQuestionVersions(id: number) {
  return request<QuestionVersionSummary[]>({
    url: `/questions/${id}/versions`,
    method: 'GET',
  })
}

export function fetchQuestionVersion(id: number, versionNo: number) {
  return request<QuestionDetail>({
    url: `/questions/${id}/versions/${versionNo}`,
    method: 'GET',
  })
}
