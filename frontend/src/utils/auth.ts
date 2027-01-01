import type { UserInfo } from '@/types/api'

export const TOKEN_STORAGE_KEY = 'ai-tutor-token'
export const PROFILE_STORAGE_KEY = 'ai-tutor-user'

/**
 * 本地会话存储：只保存 JWT 与展示用的用户资料，绝不保存密码。
 */
export function getStoredToken(): string | null {
  return localStorage.getItem(TOKEN_STORAGE_KEY)
}

export function setStoredToken(token: string) {
  localStorage.setItem(TOKEN_STORAGE_KEY, token)
}

export function getStoredProfile(): UserInfo | null {
  const raw = localStorage.getItem(PROFILE_STORAGE_KEY)
  if (!raw) {
    return null
  }
  try {
    const parsed = JSON.parse(raw) as Partial<UserInfo> | null
    if (!parsed || typeof parsed !== 'object' || typeof parsed.username !== 'string') {
      return null
    }
    return parsed as UserInfo
  } catch {
    return null
  }
}

export function setStoredProfile(profile: UserInfo) {
  localStorage.setItem(PROFILE_STORAGE_KEY, JSON.stringify(profile))
}

/**
 * 清理全部本地会话数据（令牌 + 用户资料）。
 */
export function clearStoredSession() {
  localStorage.removeItem(TOKEN_STORAGE_KEY)
  localStorage.removeItem(PROFILE_STORAGE_KEY)
}
