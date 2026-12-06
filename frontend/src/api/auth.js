import http from './http'
import { setAuth, clearAuth, getToken, getUser, updateUser } from '../utils/token'

export async function login(username, password, remember = true) {
  const res = await http.post('/api/login', { username, password, remember })
  // http 拦截器已把 success:false 变成 reject，走到这里就是成功
  // 后端 user 里带 role 与 perms（perms 已按默认基线展开成具体串），按钮判定靠它
  setAuth(res.token, res.user || {}, remember)
  return res.user
}

export async function logout() {
  try { await http.post('/api/logout', {}, { silent: true }) } catch { /* 尽力而为，失败也清本地 */ }
  clearAuth()
}

/**
 * 进系统时拉一次 /api/me，把最新 role/perms 写回本地。
 * 不做这件事，管理员改了权限就必须等人重新登录才生效 —— 而没人会主动重登。
 * silent：失败不打扰（离线/后端没起时页面照常可用，按本地那份旧权限渲染）。
 */
export async function syncMe() {
  if (!getToken()) return null
  try {
    const res = await http.get('/api/me', { silent: true })
    if (!res || !res.username) return null
    return updateUser({ ...getUser(), role: res.role, perms: res.perms })
  } catch { return null }
}

export const changePassword = (oldPassword, newPassword) =>
  http.post('/api/change-password', { oldPassword, newPassword })

export { getToken, getUser }