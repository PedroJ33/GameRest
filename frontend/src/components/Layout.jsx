import { NavLink, Navigate, Outlet } from 'react-router-dom'
import { useAuth } from '../lib/auth'
import AvisoSesion from './AvisoSesion'
import { Boton } from './ui'

const enlaces = [
  ['/', 'Dashboard'],
  ['/videojuegos', 'Videojuegos'],
  ['/jugadores', 'Jugadores'],
  ['/equipos', 'Equipos'],
  ['/torneos', 'Torneos'],
  ['/partidas', 'Partidas'],
  ['/en-curso', 'En curso'],
  ['/emparejamiento', 'Emparejar'],
  ['/temporadas', 'Temporadas'],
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
        <div className="mx-auto flex max-w-6xl flex-wrap items-center gap-x-3 gap-y-2 px-6 py-3">
          <span className="mr-auto text-xl font-black md:mr-0 tracking-wider text-accent-hover">GAMEREST</span>
          <nav aria-label="Principal" className="order-last -mx-6 flex w-[calc(100%+3rem)] gap-1 overflow-x-auto px-6 pb-1 md:order-none md:mx-0 md:w-auto md:flex-1 md:flex-wrap md:overflow-visible md:px-0 md:pb-0">
            {enlaces.map(([to, texto]) => (
              <NavLink
                key={to}
                to={to}
                end={to === '/'}
                className={({ isActive }) =>
                  `shrink-0 rounded-lg px-2 py-1.5 text-sm font-medium ${isActive ? 'bg-accent text-white' : 'text-slate-400 hover:text-white'}`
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
      <AvisoSesion />
      <main className="mx-auto max-w-6xl px-6 py-8">
        <Outlet />
      </main>
    </div>
  )
}
