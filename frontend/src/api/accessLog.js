import http from './http'
import { download } from './http'

export const listAccessLogs   = (params) => http.get('/api/access-log', { params })
export const cleanupAccessLogs = (param) => {
  const params = typeof param === 'number' ? { days: param } : param
  return http.delete('/api/access-log', { params })
}
export const exportAccessLogs  = (params) => download('/api/access-log/export', params)