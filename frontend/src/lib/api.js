import axios from 'axios'

// Cliente único: añade el JWT guardado en el login a cada petición.
export const api = axios.create({ baseURL: '/api' })

api.interceptors.request.use((config) => {
  const token = localStorage.getItem('token')
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

// Sesión vencida o cerrada en Redis (J-04): 401 con token guardado → limpiar y volver al login.
// Un 401 del propio login (credenciales malas) no tiene token guardado, así que no entra aquí.
api.interceptors.response.use(
  (r) => r,
  (e) => {
    if (e.response?.status === 401 && localStorage.getItem('token')) {
      localStorage.removeItem('token')
      localStorage.removeItem('usuario')
      window.location.assign('/login')
    }
    return Promise.reject(e)
  },
)

// ManejadorErrores del backend devuelve ProblemDetail: { detail, title }.
export const mensajeError = (e) =>
  e?.response?.data?.detail || e?.response?.data?.title || e?.message || 'Error inesperado'

export default api
