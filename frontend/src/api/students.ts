import { request } from './http'
import type { PageResponse, Student, StudentPayload, StudentQuery } from '@/types/api'

/**
 * 学生档案接口：租户由后端从 JWT 认证上下文解析，前端不传 tenant_id。
 */
export function fetchStudents(query: StudentQuery) {
  return request<PageResponse<Student>>({
    url: '/students',
    method: 'GET',
    params: {
      page: query.page,
      size: query.size,
      keyword: query.keyword || undefined,
      grade: query.grade || undefined,
      status: query.status === undefined ? undefined : query.status,
    },
  })
}

export function fetchStudent(id: number) {
  return request<Student>({
    url: `/students/${id}`,
    method: 'GET',
  })
}

export function createStudent(payload: StudentPayload) {
  return request<Student>({
    url: '/students',
    method: 'POST',
    data: payload,
  })
}

export function updateStudent(id: number, payload: StudentPayload) {
  return request<Student>({
    url: `/students/${id}`,
    method: 'PUT',
    data: payload,
  })
}

export function deleteStudent(id: number) {
  return request<void>({
    url: `/students/${id}`,
    method: 'DELETE',
  })
}
