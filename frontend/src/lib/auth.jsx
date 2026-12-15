import { createContext, useContext, useState } from 'react'
import api from './api'

const AuthContext = createContext(null)
export const useAuth = () => useContext(AuthContext)

export function AuthProvider({ children }) {
  const [usuario, setUsuario] = useState(() => JSON.parse(localStorage.getItem('usuario') || 'null'))

  // LoginResponse: { mensaje, token, tipo, jugador }. `usuario` es el JugadorResponse (con id).
  const login = async (credenciales) => {
    const { data } = await api.post('/jugadores/login', credenciales)
    localStorage.setItem('token', data.token)
    localStorage.setItem('usuario', JSON.stringify(data.jugador))
    setUsuario(data.jugador)
  }
  // Cierra la sesión también en Redis; si falla (ya vencida) igual se limpia lo local.
  const logout = async () => {
    await api.post('/jugadores/logout').catch(() => {})
    localStorage.removeItem('token')
    localStorage.removeItem('usuario')
    setUsuario(null)
  }
  return <AuthContext.Provider value={{ usuario, login, logout }}>{children}</AuthContext.Provider>
}
