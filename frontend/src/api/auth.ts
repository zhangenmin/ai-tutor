import { request } from './http'
import type { LoginRequest, LoginResponse, UserInfo } from '@/types/api'

/**
 * 账号密码登录（公开接口），成功后由调用方保存 JWT。
 */
export function login(payload: LoginRequest) {
  return request<LoginResponse>({
    url: '/auth/login',
    method: 'POST',
    data: payload,
  })
}

/**
 * 获取当前登录用户信息（需要 Bearer 令牌，租户由后端从令牌上下文解析）。
 */
export function getCurrentUser() {
  return request<UserInfo>({
    url: '/auth/me',
    method: 'GET',
  })
}
