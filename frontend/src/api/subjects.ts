import { request } from './http'
import type { PageResponse, Subject, SubjectPayload, SubjectQuery } from '@/types/api'

/**
 * 科目管理接口：租户由后端从 JWT 认证上下文解析，前端不传 tenant_id。
 */
export function fetchSubjects(query: SubjectQuery) {
  return request<PageResponse<Subject>>({
    url: '/subjects',
    method: 'GET',
    params: {
      page: query.page,
      size: query.size,
      keyword: query.keyword || undefined,
      educationStage: query.educationStage || undefined,
      grade: query.grade === undefined ? undefined : query.grade,
      status: query.status === undefined ? undefined : query.status,
    },
  })
}

export function fetchSubjectOptions() {
  return request<Subject[]>({
    url: '/subjects/options',
    method: 'GET',
  })
}

export function fetchSubject(id: number) {
  return request<Subject>({
    url: `/subjects/${id}`,
    method: 'GET',
  })
}

export function createSubject(payload: SubjectPayload) {
  return request<Subject>({
    url: '/subjects',
    method: 'POST',
    data: payload,
  })
}

export function updateSubject(id: number, payload: SubjectPayload) {
  return request<Subject>({
    url: `/subjects/${id}`,
    method: 'PUT',
    data: payload,
  })
}

export function updateSubjectStatus(id: number, status: number) {
  return request<Subject>({
    url: `/subjects/${id}/status`,
    method: 'PATCH',
    data: { status },
  })
}

export function deleteSubject(id: number) {
  return request<void>({
    url: `/subjects/${id}`,
    method: 'DELETE',
  })
}
