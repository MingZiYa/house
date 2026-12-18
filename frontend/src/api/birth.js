import http, { download } from './http'

// 查询列表
export const searchBirth = (params) => http.get('/api/birth/search', { params })
// 查询统计概览
export const summaryBirth = () => http.get('/api/birth/summary')
// 查单条
export const getBirth = (id) => http.get(`/api/birth/${id}`)
// 新增
export const insertBirth = (body) => http.post('/api/birth', body)
// 更新
export const updateBirth = (id, body) => http.put(`/api/birth/${id}`, body)
// 删除
export const deleteBirth = (id) => http.delete(`/api/birth/${id}`)
// 导出
export const exportBirth = (params) => download('/api/birth/export', params)
// 模板下载
export const templateBirth = () => download('/api/birth/template')
// 导入
export const importBirth = (fd) => http.post('/api/birth/import', fd)