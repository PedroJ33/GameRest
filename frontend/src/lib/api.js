import axios from 'axios'

// Cliente único: añade el JWT guardado en el login a cada petición.
export const api = axios.create({ baseURL: '/api' })

api.interceptors.request.use((config) => {
  const token = localStorage.getItem('token')
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

// ManejadorErrores del backend devuelve ProblemDetail: { detail, title }.
export const mensajeError = (e) =>
  e?.response?.data?.detail || e?.response?.data?.title || e?.message || 'Error inesperado'

export default api
