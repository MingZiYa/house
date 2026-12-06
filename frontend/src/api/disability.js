import http, { download } from './http'

export const searchDisability = (params) => http.get('/api/disability/search', { params })
export const getDisability    = (idCard) => http.get(`/api/disability/${idCard}`)
export const insertDisability = (body)   => http.post('/api/disability', body)
export const updateDisability = (idCard, body) => http.put(`/api/disability/${idCard}`, body)
export const deleteDisability = (idCard) => http.delete(`/api/disability/${idCard}`)
export const recalcDisability = ()       => http.post('/api/disability/recalc-roles')

export const onExport   = (params) => download('/api/disability/export', params)
export const onTemplate = ()       => download('/api/disability/template')
export const importDisability = (fd) => http.post('/api/disability/import', fd)
