import http, { download } from './http'

export const searchSubsidy = (params) => http.get('/api/subsidy/search', { params })
export const insertSubsidy = (body)   => http.post('/api/subsidy', body)
export const updateSubsidy = (idCard, body) => http.put(`/api/subsidy/${idCard}`, body)
export const deleteSubsidy = (idCard) => http.delete(`/api/subsidy/${idCard}`)
export const recalcSubsidy = ()       => http.post('/api/subsidy/recalc-roles')
export const getWarnings = ()         => http.get('/api/subsidy/warnings')

export const onExport  = (params) => download('/api/subsidy/export', params)
export const onTemplate = ()      => download('/api/subsidy/template')
export const importSubsidy = (fd) => http.post('/api/subsidy/import', fd)
