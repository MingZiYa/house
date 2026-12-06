// frontend/src/api/household.js
import http from './http'

export const searchHousehold = (params) => http.get('/search', { params })
export const addHousehold    = (body)   => http.post('/add', body)
export const updateHousehold = (body)   => http.post('/update', body)
export const getOptions      = ()       => http.get('/api/options')
export const updateRelation  = (body)   => http.post('/update-relation', body)
export const updateStatus    = (body)   => http.post('/update-status', body)
export const updatePhone     = (body)   => http.post('/update-phone', body)
export const importHousehold = (form)   => http.post('/import', form)
export const checkIdCard     = (idCard, excludeId) =>
  http.get('/api/household/check-idcard', { params: { idCard, excludeId }, silent: true })
// 新增业务前的死亡预检：silent，网络异常时静默放过，交由后端 insert 的统一断言兜底
export const checkAlive      = (idCard, biz) =>
  http.get('/api/household/check-idcard', { params: { idCard, biz }, silent: true })

export const getHouseholdOverview = (params) =>
  http.get('/api/household/overview', { params })
