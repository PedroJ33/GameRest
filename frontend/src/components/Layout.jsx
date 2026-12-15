import { NavLink, Navigate, Outlet } from 'react-router-dom'
import { useAuth } from '../lib/auth'
import { Boton } from './ui'

const enlaces = [
  ['/', 'Dashboard'],
  ['/videojuegos', 'Videojuegos'],
  ['/jugadores', 'Jugadores'],
  ['/equipos', 'Equipos'],
  ['/torneos', 'Torneos'],
  ['/partidas', 'Partidas'],
  ['/rankings', 'Rankings'],
  ['/reportes', 'Reportes'],
  ['/logros', 'Logros'],
]

// Ruta protegida: sin sesión redirige al login.
export default function Layout() {
  const { usuario, logout } = useAuth()
  if (!usuario) return <Navigate to="/login" replace />
  return (
    <div className="min-h-screen">
      <header className="sticky top-0 z-10 border-b border-ink-700 bg-ink-900/90 backdrop-blur">
        <div className="mx-auto flex max-w-6xl flex-wrap items-center gap-6 px-6 py-3">
          <span className="text-xl font-black tracking-wider text-accent-hover">GAMEREST</span>
          <nav className="flex flex-1 flex-wrap gap-1">
            {enlaces.map(([to, texto]) => (
              <NavLink
                key={to}
                to={to}
                end={to === '/'}
                className={({ isActive }) =>
                  `rounded-lg px-3 py-1.5 text-sm font-medium ${isActive ? 'bg-accent text-white' : 'text-slate-400 hover:text-white'}`
                }
              >
                {texto}
              </NavLink>
            ))}
          </nav>
          <NavLink to={`/jugadores/${usuario.id}`} className="text-sm text-slate-300 hover:text-white">
            {usuario.alias}
          </NavLink>
          <Boton variante="secundario" onClick={logout}>Salir</Boton>
        </div>
      </header>
      <main className="mx-auto max-w-6xl px-6 py-8">
        <Outlet />
      </main>
    </div>
  )
}
