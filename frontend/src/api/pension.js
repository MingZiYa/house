import http from './http'

export const searchPension = (params) => http.get('/api/pension/search', { params })
/** 显式钉死 JSON 头：插件/代理/mock 层擅自改 Content-Type 时后端会回 415 */
const JSON_CFG = { headers: { 'Content-Type': 'application/json' } }
export const insertPension = (body)   => http.post('/api/pension', body, JSON_CFG)
export const updatePension = (idCard, body) => http.put(`/api/pension/${idCard}`, body, JSON_CFG)
export const deletePension = (idCard) => http.delete(`/api/pension/${idCard}`)
export const recalcPension = ()       => http.post('/api/pension/recalc-roles')
export const importPension = (form)   => http.post('/api/pension/import', form)
export const getUpcoming60 = () => http.get('/api/pension/upcoming60')
/** 状态流转：to = 待遇申领 / 正常缴费 / 外地已领 ...；发放（待遇人员）必须带 body 金额
 *  无金额流转也必须发 `{}`（不能传 null）：null 时 axios 不设 Content-Type，后端 @RequestBody 会回 415 */
export const transitionPension = (id, to, body) =>
  http.post(`/api/pension/${id}/transition`, body || {}, { params: { to } })
/** 核查标记 */
export const verifyPension = (id, body) => http.post(`/api/pension/${id}/verify`, body)
/** 申领校验取数：主表行进入核查弹窗时补 到龄月份 / 缴费年限 */
export const applyCheckPension = (id) => http.get(`/api/pension/${id}/apply-check`)
/** 手工核定：逐条标记基本金额 + 标准生效月 */
export const markPensionBasic = (id, body) => http.post(`/api/pension/${id}/mark-basic`, body)
/** 基础金调标：preview=true 仅返回影响面 */
export const adjustPensionBasic = (params) => http.post('/api/pension/adjust-basic', null, { params })
/** 单人：按养老「职工待遇享受医保」标记同步当年职工医保（复用医保端点） */
export const syncMedicalFromPension = (idCard) =>
  http.post('/api/medical/sync-worker-from-pension', null, { params: { idCard } })
