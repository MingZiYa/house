import http, { download } from './http'

export const searchChild = (params) => http.get('/api/child/search', { params })
export const getChild    = (idCard) => http.get(`/api/child/${idCard}`)
export const insertChild = (body)   => http.post('/api/child', body)
export const updateChild = (idCard, body) => http.put(`/api/child/${idCard}`, body)
export const deleteChild = (idCard) => http.delete(`/api/child/${idCard}`)
export const recalcChild = ()       => http.post('/api/child/recalc-roles')
export const getWarnings = ()       => http.get('/api/child/warnings')

export const onExport   = (params) => download('/api/child/export', params)
export const onTemplate = ()       => download('/api/child/template')
export const importChild = (fd) => http.post('/api/child/import', fd)
