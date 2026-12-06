import http from './http'
import { download } from './http'

export const listAccessLogs   = (params) => http.get('/api/access-log', { params })
export const cleanupAccessLogs = (days) => http.delete('/api/access-log', { params: { days } })
export const exportAccessLogs  = (params) => download('/api/access-log/export', params)
