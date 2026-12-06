// token/user 的唯一存取点：同时兼容 localStorage（免登录）与 sessionStorage（会话态）。
// http.js、auth.js、router 守卫统一走这里，避免各处散写 localStorage 漏读 sessionStorage。
const TOKEN_KEY = 'house_token'
const USER_KEY = 'house_user'

export function getToken() {
  return localStorage.getItem(TOKEN_KEY) || sessionStorage.getItem(TOKEN_KEY) || ''
}

export function getUser() {
  const raw = localStorage.getItem(USER_KEY) || sessionStorage.getItem(USER_KEY) || '{}'
  try { return JSON.parse(raw) } catch { return {} }
}

export function setAuth(token, user, remember = true) {
  clearAuth()
  const store = remember ? localStorage : sessionStorage
  store.setItem(TOKEN_KEY, token)
  store.setItem(USER_KEY, JSON.stringify(user || {}))
}

export function clearAuth() {
  localStorage.removeItem(TOKEN_KEY); localStorage.removeItem(USER_KEY)
  sessionStorage.removeItem(TOKEN_KEY); sessionStorage.removeItem(USER_KEY)
}

/**
 * 原地更新本地 user（管理员改完权限后不必让人重新登录）。
 * 写哪一边由 token 当前所在位置决定，避免把短期会话态误升级成 7 天免登录。
 */
export function updateUser(user) {
  const raw = JSON.stringify(user || {})
  if (localStorage.getItem(TOKEN_KEY)) localStorage.setItem(USER_KEY, raw)
  else sessionStorage.setItem(USER_KEY, raw)
  return user
}
