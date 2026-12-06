import http from './http'

export const searchTekun = (params) => http.get('/api/tekun/search', { params })
export const insertTekun = (body)   => http.post('/api/tekun', body)
export const updateTekun = (idCard, body) => http.put(`/api/tekun/${idCard}`, body)
export const deleteTekun = (idCard) => http.delete(`/api/tekun/${idCard}`)
export const recalcTekun = ()       => http.post('/api/tekun/recalc-roles')
export const importTekun = (form)   => http.post('/api/tekun/import', form)
