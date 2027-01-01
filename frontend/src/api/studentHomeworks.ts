import { request } from './http'
import type {
  PageResponse,
  StudentHomeworkDetail,
  StudentHomeworkListItem,
  StudentHomeworkQuery,
  StudentHomeworkSubmitPayload,
} from '@/types/api'

/**
 * 学生端作业接口：仅 STUDENT 角色可访问，后端按当前登录账号关联的学生档案识别本人，
 * 响应已脱敏，不含参考答案、解析、评分标准或正确性标记。
 */
export function fetchMyHomeworks(query: StudentHomeworkQuery) {
  return request<PageResponse<StudentHomeworkListItem>>({
    url: '/student/homeworks',
    method: 'GET',
    params: {
      page: query.page,
      size: query.size,
      status: query.status || undefined,
    },
  })
}

export function fetchMyHomework(id: number) {
  return request<StudentHomeworkDetail>({
    url: `/student/homeworks/${id}`,
    method: 'GET',
  })
}

export function submitMyHomework(id: number, payload: StudentHomeworkSubmitPayload) {
  return request<StudentHomeworkDetail>({
    url: `/student/homeworks/${id}/submit`,
    method: 'POST',
    data: payload,
  })
}
