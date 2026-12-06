import http from './http'

export const getDeathWarnings = () => http.get('/api/warnings/death')
export const getTodoSummary = () => http.get('/api/warnings/todo')
export const getTodoDetail = (type) => http.get('/api/warnings/todo/detail', { params: { type } })
