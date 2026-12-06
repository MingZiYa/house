import http, { download } from './http'

export const searchEmployment  = (params) => http.get('/api/employment/search', { params })
export const insertEmployment  = (body)   => http.post('/api/employment', body)
export const updateEmployment  = (id, body) => http.put(`/api/employment/id/${id}`, body)
export const deleteEmployment  = (id)     => http.delete(`/api/employment/id/${id}`)
export const recalcEmployment  = ()       => http.post('/api/employment/recalc-roles')
export const guardEmployment   = (idCard) => http.get('/api/employment/guard', { params: { idCard } })

export const onExport    = (params) => download('/api/employment/export', params)
export const onTemplate  = ()       => download('/api/employment/template')
export const importEmployment = (fd) => http.post('/api/employment/import', fd)

/** 就业分析总览：地域四档（县内/市内县外/市外省内/省外）+ 方式/行业/收入/组别/年龄交叉 */
export const analysisEmployment = (params) => http.get('/api/employment/analysis', { params })

/** 明细穿透：area 传地域档位码，sub 传省名或市名二次收窄 */
export const analysisPeople = (params) => http.get('/api/employment/analysis/people', { params })

/** 分析结果导出：汇总口径 + 各维度分布 + 全量人员明细，多 sheet */
export const onAnalysisExport = (params) => download('/api/employment/analysis/export', params)
