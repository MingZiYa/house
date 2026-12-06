import http from './http'

export const listRelation   = (idCard) => http.get(`/api/relation/${encodeURIComponent(idCard)}`)
export const addRelation    = (body)   => http.post('/api/relation', body)
export const removeRelation = (id)     => http.delete(`/api/relation/${id}`)
export const listHouseholdRelation = (householdNo) => http.get(`/api/relation/of-household/${encodeURIComponent(householdNo)}`)
