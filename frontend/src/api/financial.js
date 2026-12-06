import http from './http'

export const searchFinancial = (params) => http.get('/api/financial/search', { params })
export const listByCard      = (idCard)  => http.get(`/api/financial/${idCard}`)
export const insertFinancial = (body)    => http.post('/api/financial', body)
export const updateFinancial = (id, body) => http.put(`/api/financial/${id}`, body)
export const deleteFinancial = (id)      => http.delete(`/api/financial/${id}`)
export const importFinancial = (form)    => http.post('/api/financial/import', form)
