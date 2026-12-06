import http from './http'

/** 统计总览 */
export const getSocialOverview = () => http.get('/api/social/overview')

/** 组别分布：各救助类型按组别聚合 */
export const getDistribution = () => http.get('/api/social/distribution')

/** 导出各组别救助分布明细 Excel */
export const exportDistribution = () => http.get('/api/social/export-distribution', { responseType: 'blob' })

/** 一证通查候选：按姓名/身份证/手机号模糊查 */
export const searchPerson = (keyword) => http.get('/api/person/search', { params: { keyword } })

/** 一证通查详情：按身份证聚合所有救助模块 */
export const lookupPerson = (idCard) => http.get('/api/person/lookup', { params: { idCard } })

/** 导出各类救助正在享受人员明细 Excel
type 可选: tekun / dibao / tuopinhu / jiancehu / gaoling / pension / severe / subsidy / employed / college */
export function exportSocial(type) {
  return http.get(`/api/social/export/${type}`, { responseType: 'blob' })
}

/** 前端通用下载（带鉴权，走 axios 拦截器） */
export function downloadBlob(blob, filename) {
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = filename
  document.body.appendChild(a)
  a.click()
  document.body.removeChild(a)
  URL.revokeObjectURL(url)
}