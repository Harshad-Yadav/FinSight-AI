import axios from 'axios'

export const api = axios.create({ baseURL: '/api', withCredentials: true, timeout: 30000 })
api.interceptors.response.use((r) => r.data, (error) => {
  const message = error.response?.data?.message || error.response?.data?.error || error.message || 'Request failed'
  return Promise.reject(new Error(message))
})

export const authApi = {
  me: () => api.get('/auth/me'), login: (body) => api.post('/auth/login', body),
  register: (body) => api.post('/auth/register', body), logout: () => api.post('/auth/logout'),
  forgot: (email) => api.post('/auth/forgot-password', { email }), reset: (body) => api.post('/auth/reset-password', body),
}

export const resourcePaths = {
  accounts: '/accounts', transactions: '/transactions', budgets: '/budgets', goals: '/savings-goals',
  reminders: '/reminders', subscriptions: '/subscriptions', notifications: '/notifications', categories: '/categories',
}

