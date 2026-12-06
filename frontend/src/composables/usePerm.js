// frontend/src/composables/usePerm.js
import { getUser } from '../utils/token'

/**
 * 前端权限判定 —— 只决定「按钮显不显示」，不是安全边界。
 * 用户可以随手改 localStorage 里的 perms 让按钮出现，但真正拦住他的是后端
 * WritePermissionInterceptor；所以这里判错不会造成越权，只会造成一次 403 提示。
 *
 * ★ ADMIN 恒为 true，与后端 Perm.isAdmin 同一条规则 —— 两边口径必须一致。
 * ★ 这里**绝不能**给空 perms 兜底成基线：后端 Perm.normalize 已经把 null（未配置）
 *   展开成基线串才发下来，所以前端拿到空串只有一种解释 —— 管理员刻意设成了只读。
 *   上一版写了 list.length ? list : DEFAULT_FOR_USER，结果是只读账号的新增/删除按钮
 *   照样亮着，一点就 403。
 */
export function can(key) {
  const u = getUser()
  if (!u || !u.username) return false
  if (u.role === 'ADMIN') return true
  return grantSet(u).includes(key)
}

function grantSet(u) {
  return String(u.perms || '').split(',').map((s) => s.trim()).filter(Boolean)
}

/** 一次读存储、判多个点：表格渲染时每行都要判，避免重复 JSON.parse。 */
export function permsOfUser() {
  const u = getUser()
  if (!u || !u.username) return []
  if (u.role === 'ADMIN') return ['*']
  return grantSet(u)
}

export const isAdmin = () => getUser().role === 'ADMIN'
