/**
 * 将接口异常转换为可直接展示给用户的提示文案。
 */
export function getErrorMessage(error: unknown, fallback: string): string {
  if (error instanceof Error && error.message) {
    return error.message
  }
  return fallback
}
