import http from './http'

// 户级分页列表（keyword: 户主名/证号/证号, status: 状态）
export const listHouseholds = (params) =>
  http.get('/api/dibao-household/list', { params })

// 一户完整信息（4 块：household + members + dependents + electric）
export const getFullHousehold = (headIdCard) =>
  http.get(`/api/dibao-household/${headIdCard}`)

// 保存/更新户级信息（householdId 有值则更新）
export const saveHousehold = (data) =>
  http.post('/api/dibao-household', data)

// 🆕 批量创建：户级信息 + 成员，一个事务提交
export const batchCreate = (household, members) =>
  http.post('/api/dibao-household/batch-create', { household, members })

export const deleteHousehold = (householdId) =>
  http.delete(`/api/dibao-household/${householdId}`)

// 抚养人 CRUD
export const addDependent = (householdId, data) =>
  http.post(`/api/dibao-household/${householdId}/dependent`, data)

export const updateDependent = (id, data) =>
  http.put(`/api/dibao-household/dependent/${id}`, data)

export const deleteDependent = (id) =>
  http.delete(`/api/dibao-household/dependent/${id}`)

// 电费号 upsert（一户一条）
export const saveElectric = (householdId, data) =>
  http.post(`/api/dibao-household/${householdId}/electric`, data)

export const deleteElectric = (id) =>
  http.delete(`/api/dibao-household/electric/${id}`)

// 🆕 导出 Excel（blob 方式接收文件流）
export const exportHouseholds = (keyword, status) =>
  http.get('/api/dibao-household/export', {
    params: { keyword, status },
    responseType: 'blob'
  })

// 🆕 按身份证查金融账号（开户银行 + 账号），复用 FinancialController
export const getFinancialByCard = (idCard) =>
  http.get(`/api/financial/${idCard}`)