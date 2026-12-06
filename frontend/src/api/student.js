import http, { download } from './http'

export const searchStudent = (params) => http.get('/api/student/search', { params })
export const listStudent   = (idCard) => http.get(`/api/student/card/${idCard}`)
export const insertStudent = (body)   => http.post('/api/student', body)
export const updateStudent = (id, body) => http.put(`/api/student/id/${id}`, body)
export const deleteStudent = (id)     => http.delete(`/api/student/id/${id}`)
export const recalcStudent = ()       => http.post('/api/student/recalc-roles')
export const getWarnings   = ()       => http.get('/api/student/warnings')

export const onExport    = (params) => download('/api/student/export', params)
export const onTemplate  = ()       => download('/api/student/template')
export const importStudent = (fd) => http.post('/api/student/import', fd)