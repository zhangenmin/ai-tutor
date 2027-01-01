const DEFAULT_REDIRECT = '/dashboard'

/**
 * 校验登录后的跳转地址，仅允许站内绝对路径，避免开放重定向与跳回登录页。
 */
export function resolveSafeRedirect(raw: unknown): string {
  if (typeof raw !== 'string') {
    return DEFAULT_REDIRECT
  }
  const target = raw.trim()
  if (
    !target.startsWith('/') ||
    target.startsWith('//') ||
    target.startsWith('/login') ||
    target.includes('\\')
  ) {
    return DEFAULT_REDIRECT
  }
  return target
}
