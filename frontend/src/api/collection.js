import http, { download } from './http'

export const searchCollection = (params) => http.get('/api/medical-collection/search', { params })
export const exportCollection = (params) => download('/api/medical-collection/export', params)
