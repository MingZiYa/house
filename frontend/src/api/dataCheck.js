import http from './http'

export const getCheckSummary = () => http.get('/api/data-check/summary')
export const getCheckDetail  = (check) => http.get('/api/data-check/detail', { params: { check } })
