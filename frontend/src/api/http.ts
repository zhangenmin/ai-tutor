import axios, { AxiosError, type AxiosRequestConfig } from 'axios'
import type { ApiResponse } from '@/types/api'
import { clearStoredSession, getStoredToken, TOKEN_STORAGE_KEY } from '@/utils/auth'

export { TOKEN_STORAGE_KEY }

const http = axios.create({
  // 开发环境走 Vite 代理（/api -> http://127.0.0.1:8080），生产环境可通过 VITE_API_BASE_URL 指向网关地址
  baseURL: import.meta.env.VITE_API_BASE_URL || '/api',
  timeout: 15000,
  headers: {
    'Content-Type': 'application/json',
  },
})

let unauthorizedHandler: (() => void) | null = null

/**
 * 注册 401 统一处理回调（由入口在 Pinia 与 Router 就绪后注册），
 * 用于清理用户状态并跳转登录页。
 */
export function setUnauthorizedHandler(handler: () => void) {
  unauthorizedHandler = handler
}

http.interceptors.request.use((config) => {
  const token = getStoredToken()
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

/**
 * 统一的接口错误类型：保留后端业务码与 traceId，便于问题定位。
 */
export class ApiError extends Error {
  readonly code: number
  readonly traceId?: string

  constructor(message: string, code: number, traceId?: string) {
    super(message)
    this.name = 'ApiError'
    this.code = code
    this.traceId = traceId
  }
}

function isSessionBootstrapUrl(url: string | undefined): boolean {
  if (!url) {
    return false
  }
  // 登录失败由登录页展示错误；/auth/me 的会话校验由路由守卫负责跳转，避免重复导航
  return url.startsWith('/auth/login') || url.startsWith('/auth/me')
}

http.interceptors.response.use(
  (response) => response,
  (error: AxiosError<ApiResponse<unknown>>) => {
    const status = error.response?.status ?? 0
    const body = error.response?.data
    const message =
      body?.message ||
      (error.code === 'ECONNABORTED' ? '请求超时，请稍后重试' : '无法连接到后端服务')
    if (status === 401) {
      // 令牌缺失、无效或过期：统一清理本地认证状态，受保护请求由回调跳转登录页
      clearStoredSession()
      if (!isSessionBootstrapUrl(error.config?.url)) {
        unauthorizedHandler?.()
      }
    }
    return Promise.reject(new ApiError(message, body?.code ?? status, body?.traceId))
  },
)

/**
 * 发起请求并解包统一响应：仅当业务码为 200 时返回 data，否则抛出 ApiError。
 */
export async function request<T>(config: AxiosRequestConfig): Promise<T> {
  const response = await http.request<ApiResponse<T>>(config)
  const body = response.data
  if (!body || body.code !== 200) {
    throw new ApiError(body?.message ?? '服务响应格式异常', body?.code ?? -1, body?.traceId)
  }
  return body.data
}

export default http
