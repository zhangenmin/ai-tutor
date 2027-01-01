import { request } from './http'
import type {
  KnowledgePoint,
  KnowledgePointCreatePayload,
  KnowledgePointMovePayload,
  KnowledgePointNode,
  KnowledgePointTreeQuery,
  KnowledgePointUpdatePayload,
} from '@/types/api'

/**
 * 知识点管理接口：租户由后端从 JWT 认证上下文解析，前端不传 tenant_id。
 */
export function fetchKnowledgePointTree(query: KnowledgePointTreeQuery) {
  return request<KnowledgePointNode[]>({
    url: '/knowledge-points/tree',
    method: 'GET',
    params: {
      subjectId: query.subjectId,
      grade: query.grade === undefined ? undefined : query.grade,
      status: query.status === undefined ? undefined : query.status,
      keyword: query.keyword || undefined,
    },
  })
}

export function fetchKnowledgePoint(id: number) {
  return request<KnowledgePoint>({
    url: `/knowledge-points/${id}`,
    method: 'GET',
  })
}

export function fetchKnowledgePointParent(id: number) {
  return request<KnowledgePoint | undefined>({
    url: `/knowledge-points/${id}/parent`,
    method: 'GET',
  })
}

export function fetchKnowledgePointChildren(id: number) {
  return request<KnowledgePoint[]>({
    url: `/knowledge-points/${id}/children`,
    method: 'GET',
  })
}

export function createKnowledgePoint(payload: KnowledgePointCreatePayload) {
  return request<KnowledgePoint>({
    url: '/knowledge-points',
    method: 'POST',
    data: payload,
  })
}

export function updateKnowledgePoint(id: number, payload: KnowledgePointUpdatePayload) {
  return request<KnowledgePoint>({
    url: `/knowledge-points/${id}`,
    method: 'PUT',
    data: payload,
  })
}

export function updateKnowledgePointSort(id: number, sortOrder: number) {
  return request<KnowledgePoint>({
    url: `/knowledge-points/${id}/sort`,
    method: 'PATCH',
    data: { sortOrder },
  })
}

export function moveKnowledgePoint(id: number, payload: KnowledgePointMovePayload) {
  return request<KnowledgePoint>({
    url: `/knowledge-points/${id}/move`,
    method: 'PATCH',
    data: payload,
  })
}

export function deleteKnowledgePoint(id: number) {
  return request<void>({
    url: `/knowledge-points/${id}`,
    method: 'DELETE',
  })
}
