import axios from 'axios'
import { ElMessage } from 'element-plus'
import { startProgress, endProgress } from './progress'
import { getToken, clearAuth } from '../utils/token'

const http = axios.create({ baseURL: '/', timeout: 20000 })

// 登录态失效：清 token 并跳登录页（hash 路由，用 location 避免与 router 循环 import）
function redirectToLogin() {
  clearAuth()
  if (!location.hash.startsWith('#/login')) location.hash = '#/login'
}

// 请求：非静默请求计入顶部进度条；统一带上 Authorization
http.interceptors.request.use((cfg) => {
  if (!cfg.silent) startProgress()
  const token = getToken()
  if (token) cfg.headers.Authorization = 'Bearer ' + token
  return cfg
})

// 后端约定：普通 JSON 接口统一返回 { success, data, total, page, size, totalPages, message }
http.interceptors.response.use(
  (res) => {
    const silent = !!(res.config && res.config.silent)
    if (!silent) endProgress()
    const d = res.data
    if (d && d.success === false) {
      const msg = d.message || '请求失败'
      if (!silent) ElMessage.error(msg)
      return Promise.reject(Object.assign(new Error(msg), { silent, data: d }))
    }
    return d
  },
  (err) => {
    const silent = !!(err.config && err.config.silent)
    if (!silent) endProgress()
    const s = err.response && err.response.status
    if (s === 401) {
      redirectToLogin()
      const msg = '登录状态失效，请重新登录'
      if (!silent) ElMessage.error(msg)
      return Promise.reject(Object.assign(err, { friendlyMessage: msg, silent }))
    }
    // ★ 403 ≠ 掉线：权限闸门拦下的是"已登录但没这个能力"。
    //   以前 401/403 合并处理，普通用户点一下导入就被踢回登录页、丢掉正在填的表单，
    //   权限功能上线后这会变成惩罚机制。这里绝不清 token、不跳登录。
    if (s === 403) {
      const d = (err.response && err.response.data) || {}
      const msg = d.message || '没有该操作权限，请联系管理员开通'
      if (!silent) ElMessage.error(msg)
      return Promise.reject(Object.assign(err, { friendlyMessage: msg, silent, noPerm: true }))
    }
    const msg = mapError(err)
    if (!silent) ElMessage.error(msg)
    return Promise.reject(Object.assign(err, { friendlyMessage: msg, silent }))
  }
)

// 统一错误口径：超时 / 离线 / 鉴权 / 5xx / 4xx / 后端 message
function mapError(err) {
  if (err.code === 'ECONNABORTED' || /timeout/i.test(err.message || '')) {
    return '请求超时，请检查网络后重试'
  }
  if (!err.response) return '网络连接失败，请检查网络'
  const s = err.response.status
  if (s === 401 || s === 403) return '登录状态失效或无权限'
  if (s === 404) return '请求的接口不存在（404）'
  if (s >= 500) return '服务器异常，请稍后重试'
  return (err.response.data && err.response.data.message) || `请求失败（${s}）`
}

// 导出 / 模板：带 Authorization 用 fetch 取二进制流再触发下载。
// token 走请求头、不进 URL，因此不会写进浏览器历史/ Referer。
export async function download(url, params = {}) {
  const qs = new URLSearchParams(
    Object.fromEntries(Object.entries(params).filter(([, v]) => v !== '' && v != null))
  ).toString()
  const full = qs ? `${url}${url.includes('?') ? '&' : '?'}${qs}` : url
  const token = getToken()

  startProgress()
  try {
    const resp = await fetch(full, {
      headers: token ? { Authorization: 'Bearer ' + token } : {}
    })
    if (resp.status === 401) { redirectToLogin(); ElMessage.error('登录状态失效，请重新登录'); return }
    // 导出权限被拦时同理：留在原页，只说一句没权限。后端 message 形如「没有「数据导出」权限…」
    if (resp.status === 403) {
      let msg = '没有该操作权限，请联系管理员开通'
      try { const j = await resp.json(); if (j && j.message) msg = j.message } catch { /* 非 JSON 响应沿用兜底文案 */ }
      ElMessage.error(msg)
      return
    }
    if (!resp.ok) { ElMessage.error(`下载失败（${resp.status}）`); return }

    // 文件名：后端用 URLEncoder 编码进 Content-Disposition 的 filename=
    let filename = '下载.xlsx'
    const cd = resp.headers.get('Content-Disposition') || ''
    const m = cd.match(/filename\*?=(?:UTF-8'')?"?([^";]+)"?/i)
    if (m) { try { filename = decodeURIComponent(m[1]) } catch { filename = m[1] } }

    const blob = await resp.blob()
    const objUrl = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = objUrl
    a.download = filename
    document.body.appendChild(a)
    a.click()
    a.remove()
    URL.revokeObjectURL(objUrl)
  } catch (e) {
    ElMessage.error('下载失败，请检查网络后重试')
  } finally {
    endProgress()
  }
}

export default http
