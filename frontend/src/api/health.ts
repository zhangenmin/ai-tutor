import { request } from './http'
import type { HealthInfo } from '@/types/api'

/**
 * 查询后端健康状态（公开接口，无需登录）。
 */
export function getHealth() {
  return request<HealthInfo>({
    url: '/health',
    method: 'GET',
    timeout: 5000,
  })
}
