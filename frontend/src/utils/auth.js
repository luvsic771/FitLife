/**
 * FitLife 认证状态工具
 * 统一管理 JWT token、用户信息、首次引导状态
 */

const TOKEN_KEY = 'token'
const USER_KEY = 'user'
const ONBOARDING_KEY = 'fitlife_onboarding_completed'

/**
 * 保存登录状态（JWT + 用户信息）
 */
export function saveAuth(token, user) {
  localStorage.setItem(TOKEN_KEY, token)
  localStorage.setItem(USER_KEY, JSON.stringify(user))
}

/**
 * 清除登录状态
 */
export function clearAuth() {
  localStorage.removeItem(TOKEN_KEY)
  localStorage.removeItem(USER_KEY)
}

/**
 * 获取 JWT token
 */
export function getToken() {
  return localStorage.getItem(TOKEN_KEY)
}

/**
 * 获取当前用户信息（已解析）
 */
export function getUser() {
  try {
    return JSON.parse(localStorage.getItem(USER_KEY) || '{}')
  } catch {
    return {}
  }
}

/**
 * 判断是否已登录
 */
export function isLoggedIn() {
  return !!getToken()
}

/**
 * 检查首次引导是否已完成
 */
export function isOnboardingCompleted() {
  return localStorage.getItem(ONBOARDING_KEY) === 'true'
}

/**
 * 标记首次引导已完成
 */
export function markOnboardingCompleted() {
  localStorage.setItem(ONBOARDING_KEY, 'true')
}

/**
 * 检查是否为新注册用户（首次登录，尚未完成引导）
 * 判断逻辑：已登录且引导未完成
 */
export function isFirstLogin() {
  return isLoggedIn() && !isOnboardingCompleted()
}
