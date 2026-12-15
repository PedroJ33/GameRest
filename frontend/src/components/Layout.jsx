import { NavLink, Navigate, Outlet } from 'react-router-dom'
import { useAuth } from '../lib/auth'
import AvisoSesion from './AvisoSesion'
import { Boton } from './ui'

const grupos = [
  ['General', [['/', 'Dashboard']]],
  ['Catálogo', [['/videojuegos', 'Videojuegos'], ['/jugadores', 'Jugadores'], ['/equipos', 'Equipos']]],
  ['Competición', [['/torneos', 'Torneos'], ['/partidas', 'Partidas'], ['/en-curso', 'En curso'], ['/emparejamiento', 'Emparejar'], ['/temporadas', 'Temporadas']]],
  ['Análisis', [['/rankings', 'Rankings'], ['/reportes', 'Reportes'], ['/logros', 'Logros']]],
]
const enlaces = grupos.flatMap(([, items]) => items)

const claseEnlace = ({ isActive }) =>
  `block shrink-0 rounded-control px-3 py-1.5 text-sm font-medium transition-colors duration-150 ${
    isActive ? 'bg-paper text-ink shadow-card' : 'text-mid-gray hover:bg-canvas hover:text-ink'
  }`

export const Marca = ({ className = '' }) => (
  <span className={`inline-flex items-center gap-2 text-base font-semibold tracking-[-0.025em] text-ink ${className}`}>
    <span aria-hidden="true" className="size-2.5 rounded-[3px] bg-ember" />
    GameRest
  </span>
)

// Ruta protegida: sin sesión redirige al login.
export default function Layout() {
  const { usuario, logout } = useAuth()
  if (!usuario) return <Navigate to="/login" replace />

  const cuenta = (
    <div className="flex items-center gap-2">
      <NavLink
        to={`/jugadores/${usuario.id}`}
        className="flex min-w-0 items-center gap-2 rounded-control px-2 py-1.5 text-sm font-medium text-ink hover:bg-canvas"
      >
        <span aria-hidden="true" className="grid size-7 shrink-0 place-items-center rounded-full bg-ink text-caption font-semibold text-paper uppercase">
          {usuario.alias?.[0]}
        </span>
        <span className="truncate">{usuario.alias}</span>
      </NavLink>
      <Boton variante="contorno" onClick={logout} className="ml-auto h-8 px-3">Salir</Boton>
    </div>
  )

  return (
    <div className="min-h-screen lg:grid lg:grid-cols-[240px_1fr]">
      {/* Escritorio: barra lateral */}
      <aside className="sticky top-0 hidden h-screen flex-col border-r border-hairline bg-surface-alt px-3 py-5 lg:flex">
        <Marca className="px-3" />
        <nav aria-label="Principal" className="mt-8 flex-1 space-y-6 overflow-y-auto">
          {grupos.map(([nombre, items]) => (
            <div key={nombre}>
              <p className="px-3 pb-1.5 text-caption font-medium text-mid-gray uppercase">{nombre}</p>
              <ul className="space-y-0.5">
                {items.map(([to, texto]) => (
                  <li key={to}>
                    <NavLink to={to} end={to === '/'} className={claseEnlace}>{texto}</NavLink>
                  </li>
                ))}
              </ul>
            </div>
          ))}
        </nav>
        <div className="border-t border-hairline pt-3">{cuenta}</div>
      </aside>

      <div className="min-w-0">
        {/* Móvil y tableta: barra superior con menú desplazable */}
        <header className="sticky top-0 z-10 border-b border-hairline bg-surface-alt/90 backdrop-blur lg:hidden">
          <div className="flex items-center justify-between gap-3 px-4 pt-3 sm:px-6">
            <Marca />
            {cuenta}
          </div>
          <nav aria-label="Principal" className="flex gap-1 overflow-x-auto px-4 py-2 [scrollbar-width:none] sm:px-6">
            {enlaces.map(([to, texto]) => (
              <NavLink key={to} to={to} end={to === '/'} className={claseEnlace}>{texto}</NavLink>
            ))}
          </nav>
        </header>
        <AvisoSesion />
        <main className="mx-auto max-w-[1280px] px-4 py-8 sm:px-6 lg:px-10 lg:py-12">
          <Outlet />
        </main>
      </div>
    </div>
  )
}
