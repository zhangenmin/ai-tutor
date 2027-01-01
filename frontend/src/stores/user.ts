import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { getCurrentUser, login as loginRequest } from '@/api/auth'
import type { LoginRequest, UserInfo } from '@/types/api'
import {
  clearStoredSession,
  getStoredProfile,
  getStoredToken,
  setStoredProfile,
  setStoredToken,
} from '@/utils/auth'

const ROLE_LABELS: Record<string, string> = {
  TENANT_ADMIN: '租户管理员',
  TEACHER: '教师',
  STUDENT: '学生',
  PARENT: '家长',
}

/**
 * 用户会话状态：JWT 与当前用户资料。
 * 登录成功后保存令牌并通过 /api/auth/me 或登录响应填充用户资料；不保存密码。
 */
export const useUserStore = defineStore('user', () => {
  const token = ref<string | null>(getStoredToken())
  const profile = ref<UserInfo | null>(getStoredProfile())
  // 本次页面加载是否已向后端校验过会话（刷新页面后会重新校验 /api/auth/me）
  const sessionChecked = ref(false)

  const isLoggedIn = computed(() => Boolean(token.value))
  const displayName = computed(() => profile.value?.nickname?.trim() || profile.value?.username || '用户')
  const avatarText = computed(() => displayName.value.charAt(0) || '用')
  const roleLabel = computed(() => {
    const roleCode = profile.value?.roleCode
    if (!roleCode) {
      return '未知角色'
    }
    return ROLE_LABELS[roleCode] ?? roleCode
  })
  const tenantLabel = computed(() => profile.value?.tenantName || profile.value?.tenantCode || '未知租户')

  function applyProfile(info: UserInfo) {
    profile.value = info
    setStoredProfile(info)
  }

  async function login(credentials: LoginRequest) {
    const result = await loginRequest(credentials)
    token.value = result.token
    setStoredToken(result.token)
    applyProfile(result.user)
    sessionChecked.value = true
    return result
  }

  /**
   * 调用 GET /api/auth/me 获取当前登录用户的最新信息。
   */
  async function fetchProfile() {
    const info = await getCurrentUser()
    applyProfile(info)
    sessionChecked.value = true
    return info
  }

  /**
   * 确保当前会话有效：本地有令牌但本次加载尚未校验时请求 /api/auth/me。
   *
   * @returns 会话有效返回 true；无令牌、令牌失效或校验失败时清理会话并返回 false
   */
  async function ensureSession(): Promise<boolean> {
    if (!token.value) {
      return false
    }
    if (sessionChecked.value && profile.value) {
      return true
    }
    try {
      await fetchProfile()
      return true
    } catch {
      // 401 时拦截器已清理本地存储；403（账号停用）等情况同样不再保持登录状态
      clearSession()
      return false
    }
  }

  function clearSession() {
    token.value = null
    profile.value = null
    sessionChecked.value = false
    clearStoredSession()
  }

  /**
   * 退出登录：JWT 为无状态令牌，后端没有登出接口，清理本地会话即完成退出。
   */
  function logout() {
    clearSession()
  }

  return {
    token,
    profile,
    sessionChecked,
    isLoggedIn,
    displayName,
    avatarText,
    roleLabel,
    tenantLabel,
    login,
    fetchProfile,
    ensureSession,
    clearSession,
    logout,
  }
})
