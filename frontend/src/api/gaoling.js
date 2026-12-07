import http from './http'

export const searchGaoling = (params) => http.get('/api/gaoling/search', { params })
export const insertGaoling = (body)   => http.post('/api/gaoling', body)
export const updateGaoling = (idCard, body) => http.put(`/api/gaoling/${idCard}`, body)
export const deleteGaoling = (idCard) => http.delete(`/api/gaoling/${idCard}`)
export const recalcGaoling = ()       => http.post('/api/gaoling/recalc-roles')
export const getUpcoming80 = () => http.get('/api/gaoling/upcoming80')
export const getFinancialAccounts = (idCard) => http.get('/api/gaoling/financial-accounts', { params: { idCard } })
export const getFamilyCandidates = (idCard) => http.get('/api/gaoling/family-candidates', { params: { idCard } })
export const getApplicationPreview = (idCard) => http.get(`/api/gaoling/${idCard}/preview`)
export const importGaoling = (fd) => http.post('/api/gaoling/import', fd)