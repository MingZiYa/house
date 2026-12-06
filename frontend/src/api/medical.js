import http from './http'

export const searchMedical = (params) => http.get('/api/medical/search', { params })
export const insertMedical = (body)   => http.post('/api/medical', body)
export const updateMedical = (id, body) => http.put(`/api/medical/id/${id}`, body)
export const deleteMedical = (id)     => http.delete(`/api/medical/id/${id}`)
export const recomputeInsuranceTypes = () => http.post('/api/medical/recompute-insurance-types')
export const syncWorkerInsurance = () => http.post('/api/medical/sync-worker-insurance')
/** 批量：把所有勾选「职工待遇享受医保」的养老（退休）人员同步进当年职工医保 */
export const syncWorkerRetireInsurance = () => http.post('/api/medical/sync-worker-from-pension-batch')
export const importMedical = (form)   => http.post('/api/medical/import', form, { timeout: 300000 })
export const getAnnualSummary = (year) => http.get('/api/medical/summary', { params: { year } })
export const getMedicalTrend = (params) => http.get('/api/medical/trend', { params })
export const getMedicalTrendSeries = (params) => http.get('/api/medical/trend-series', { params })
export const listMedicalByIdCard = (idCard) => http.get(`/api/medical/list/${encodeURIComponent(idCard)}`)
export const getMedicalAnalysis = (year) => http.get('/api/medical/analysis', { params: { year } })