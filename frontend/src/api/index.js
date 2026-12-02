import http from './http'

export const authApi = {
  login: (data) => http.post('/auth/login', data),
  register: (data) => http.post('/auth/register', data),
  logout: () => http.post('/auth/logout'),
  me: () => http.get('/auth/me'),
  updateMe: (data) => http.put('/auth/me', data)
}

export const labApi = {
  page: (params) => http.get('/labs', { params }),
  detail: (id) => http.get(`/labs/${id}`),
  create: (data) => http.post('/labs', data),
  update: (id, data) => http.put(`/labs/${id}`, data),
  remove: (id) => http.delete(`/labs/${id}`),
  availability: (id, date) => http.get(`/labs/${id}/availability`, { params: { date } })
}

export const reservationApi = {
  page: (params) => http.get('/reservations', { params }),
  detail: (id) => http.get(`/reservations/${id}`),
  create: (data) => http.post('/reservations', data),
  reschedule: (id, data) => http.put(`/reservations/${id}`, data),
  cancel: (id) => http.delete(`/reservations/${id}`),
  finish: (id) => http.post(`/reservations/${id}/finish`)
}

export const approvalApi = {
  pending: (params) => http.get('/approvals/pending', { params }),
  decide: (data) => http.post('/approvals', data)
}

export const deviceApi = {
  page: (params) => http.get('/devices', { params }),
  create: (data) => http.post('/devices', data),
  update: (id, data) => http.put(`/devices/${id}`, data),
  remove: (id) => http.delete(`/devices/${id}`),
  scrap: (id, remark = '报废') => http.put(`/devices/${id}/scrap`, { remark }),
  categories: () => http.get('/device-categories'),
  createCategory: (data) => http.post('/device-categories', data),
  updateCategory: (id, data) => http.put(`/device-categories/${id}`, data),
  removeCategory: (id) => http.delete(`/device-categories/${id}`)
}

export const maintenanceApi = {
  page: (params) => http.get('/maintenances', { params }),
  report: (data) => http.post('/maintenances', data),
  assign: (id, data) => http.put(`/maintenances/${id}/assign`, data),
  finish: (id, data) => http.put(`/maintenances/${id}/finish`, data)
}

export const violationApi = {
  page: (params) => http.get('/violations', { params }),
  record: (data) => http.post('/violations', data)
}

export const announceApi = {
  page: (params) => http.get('/announcements', { params }),
  create: (data) => http.post('/announcements', data),
  update: (id, data) => http.put(`/announcements/${id}`, data)
}

export const userApi = {
  page: (params) => http.get('/users', { params }),
  roles: () => http.get('/users/roles'),
  create: (data) => http.post('/users', data),
  update: (id, data) => http.put(`/users/${id}`, data),
  changeStatus: (id, status) => http.put(`/users/${id}/status`, { status }),
  resetPassword: (id, password) => http.put(`/users/${id}/password`, { password })
}

export const statsApi = {
  overview: () => http.get('/stats/overview'),
  labs: () => http.get('/stats/labs'),
  heatmap: (params) => http.get('/analytics/heatmap', { params }),
  faultRanking: (limit = 10) => http.get('/analytics/fault-ranking', { params: { limit } }),
  faultTrend: () => http.get('/analytics/fault-trend')
}
