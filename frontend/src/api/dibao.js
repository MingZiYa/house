import http from './http'

export const searchDibao  = (params) => http.get('/api/dibao/search', { params })
export const insertDibao  = (body)   => http.post('/api/dibao', body)
export const updateDibao  = (idCard, body) => http.put(`/api/dibao/${idCard}`, body)
export const deleteDibao  = (idCard) => http.delete(`/api/dibao/${idCard}`)
export const changeHead   = (oldHeadIdCard, newHeadIdCard) =>
  http.put('/api/dibao/head', { oldHeadIdCard, newHeadIdCard })
export const recalcDibao  = ()       => http.post('/api/dibao/recalc-roles')
export const importDibao  = (form)   => http.post('/api/dibao/import', form)
