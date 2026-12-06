import http from './http'

export const listUsers     = ()              => http.get('/api/user/list')
export const createUser    = (body)          => http.post('/api/user', body)
export const resetPassword = (id, body)      => http.put(`/api/user/${id}/password`, body)
export const setEnabled    = (id, body)      => http.put(`/api/user/${id}/enabled`, body)
export const deleteUser    = (id)            => http.delete(`/api/user/${id}`)
export const updatePerms   = (id, body)      => http.put(`/api/user/${id}/perms`, body)
export const permCatalog   = ()              => http.get('/api/user/perm-catalog')
