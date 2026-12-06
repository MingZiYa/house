import http from './http'

/** 当前参保年度：读值 + 候选年份 + 是否为临时覆盖态 */
export const getBusinessYear = () => http.get('/api/business-year')

/**
 * 切换参保年度；传 'default' 回到 application.properties 的配置值。
 * 后端会顺带跑一次全量对账（扫医保全表 + 更新居民表），按最坏情况放宽超时。
 */
export const setBusinessYear = (year) => http.post('/api/business-year', { year }, { timeout: 120000 })
