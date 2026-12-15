import { useCallback, useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { api, mensajeError } from '../lib/api'
import { useAuth } from '../lib/auth'
import { Aviso, Boton, Campo, Cargando, Etiqueta, Selector, Tarjeta, Titulo } from '../components/ui'

const fecha = (d) => (d ? new Date(d).toLocaleDateString() : '—')

export default function EquipoDetalle() {
  const { id } = useParams()
  const { usuario } = useAuth()
  const [equipo, setEquipo] = useState(null)
  const [stats, setStats] = useState(null)
  const [historial, setHistorial] = useState([])
  const [solicitudes, setSolicitudes] = useState([])
  const [alias, setAlias] = useState({})
  const [jugadores, setJugadores] = useState([])
  const [error, setError] = useState('')
  const [ok, setOk] = useState('')
  const [nuevo, setNuevo] = useState({ jugadorId: '', rol: 'MIEMBRO' })

  const cargar = useCallback(async () => {
    try {
      const [e, s, h, sol, js] = await Promise.all([
        api.get(`/equipos/${id}`),
        api.get(`/equipos/${id}/estadisticas`),
        api.get(`/equipos/${id}/miembros/historial`),
        api.get(`/equipos/${id}/solicitudes`),
        api.get('/jugadores'),
      ])
      setEquipo(e.data)
      setStats(s.data)
      setHistorial(h.data)
      setSolicitudes(sol.data)
      setJugadores(js.data)
      setAlias(Object.fromEntries(js.data.map((j) => [j.id, j.alias])))
    } catch (e) {
      setError(mensajeError(e))
    }
  }, [id])

  useEffect(() => {
    cargar()
  }, [cargar])

  async function accion(fn, msg) {
    setError('')
    setOk('')
    try {
      await fn()
      setOk(msg)
      await cargar()
    } catch (e) {
      setError(mensajeError(e))
    }
  }

  if (!equipo) return error ? <Aviso>{error}</Aviso> : <Cargando />

  const nombre = (jid) => alias[jid] || jid
  const esCapitan = usuario?.id === equipo.capitanId
  const activos = (equipo.miembros || []).filter((m) => !m.fechaSalida)
  const esMiembro = activos.some((m) => m.jugadorId === usuario?.id)
  const pendientes = solicitudes.filter((s) => s.estado === 'PENDIENTE')
  const yaSolicito = pendientes.some((s) => s.jugadorId === usuario?.id)
  const noMiembros = jugadores.filter((j) => !activos.some((m) => m.jugadorId === j.id))

  return (
    <div className="space-y-6">
      <Titulo accion={<Link to="/equipos" className="text-sm text-slate-400 hover:text-white">← Equipos</Link>}>
        {equipo.nombre}
      </Titulo>
      <Aviso>{error}</Aviso>
      <Aviso tipo="ok">{ok}</Aviso>

      <Tarjeta>
        <div className="flex flex-wrap items-center gap-3">
          <Etiqueta>{equipo.tag}</Etiqueta>
          <span className="text-slate-400">{equipo.pais}</span>
          <span className="text-slate-400">Capitán: <span className="text-gold">{nombre(equipo.capitanId)}</span></span>
          <span className="text-slate-500">Creado {fecha(equipo.fechaCreacion)}</span>
        </div>
        {usuario && !esMiembro && !yaSolicito && (
          <Boton className="mt-4" onClick={() => accion(() => api.post(`/equipos/${id}/solicitudes`), 'Solicitud enviada')}>
            Solicitar ingreso
          </Boton>
        )}
        {yaSolicito && <p className="mt-4 text-sm text-gold">Tu solicitud está pendiente.</p>}
      </Tarjeta>

      {stats && (
        <div className="grid grid-cols-2 gap-4 md:grid-cols-4">
          {[
            ['Partidas', stats.partidasJugadas],
            ['Victorias', stats.victorias],
            ['Derrotas', stats.derrotas],
            ['Torneos ganados', stats.torneosGanados],
          ].map(([k, v]) => (
            <Tarjeta key={k}>
              <p className="text-sm text-slate-400">{k}</p>
              <p className="text-3xl font-extrabold text-gold">{v ?? 0}</p>
            </Tarjeta>
          ))}
        </div>
      )}

      <Tarjeta>
        <h2 className="mb-3 text-xl font-bold text-white">Miembros</h2>
        {activos.length === 0 && <p className="text-slate-500">Sin miembros activos.</p>}
        <ul className="divide-y divide-ink-700">
          {activos.map((m) => (
            <li key={m.jugadorId} className="flex flex-wrap items-center justify-between gap-2 py-2">
              <span>
                <Link to={`/jugadores/${m.jugadorId}`} className="font-medium text-white hover:text-gold">{nombre(m.jugadorId)}</Link>
                <span className="ml-2 text-sm text-slate-400">{m.rol}</span>
                <span className="ml-2 text-xs text-slate-500">desde {fecha(m.fechaIngreso)}</span>
              </span>
              {esCapitan && m.jugadorId !== equipo.capitanId && (
                <span className="flex gap-2">
                  <Boton variante="secundario" onClick={() => accion(() => api.put(`/equipos/${id}/capitan`, { nuevoCapitanId: m.jugadorId }), 'Capitanía transferida')}>
                    Hacer capitán
                  </Boton>
                  <Boton variante="peligro" onClick={() => accion(() => api.delete(`/equipos/${id}/miembros/${m.jugadorId}`), 'Miembro retirado')}>
                    Retirar
                  </Boton>
                </span>
              )}
            </li>
          ))}
        </ul>

        {esCapitan && (
          <form
            className="mt-4 grid gap-3 border-t border-ink-700 pt-4 sm:grid-cols-3"
            onSubmit={(ev) => {
              ev.preventDefault()
              accion(() => api.post(`/equipos/${id}/miembros`, nuevo), 'Miembro agregado')
            }}
          >
            <Selector etiqueta="Jugador" required value={nuevo.jugadorId} onChange={(e) => setNuevo({ ...nuevo, jugadorId: e.target.value })}>
              <option value="">Selecciona…</option>
              {noMiembros.map((j) => (
                <option key={j.id} value={j.id}>{j.alias}</option>
              ))}
            </Selector>
            <Campo etiqueta="Rol" required value={nuevo.rol} onChange={(e) => setNuevo({ ...nuevo, rol: e.target.value })} />
            <div className="flex items-end"><Boton type="submit">Agregar miembro</Boton></div>
          </form>
        )}
      </Tarjeta>

      <Tarjeta>
        <h2 className="mb-3 text-xl font-bold text-white">Solicitudes de ingreso</h2>
        {pendientes.length === 0 ? (
          <p className="text-slate-500">No hay solicitudes pendientes.</p>
        ) : (
          <ul className="divide-y divide-ink-700">
            {pendientes.map((s) => (
              <li key={s.jugadorId} className="flex flex-wrap items-center justify-between gap-2 py-2">
                <span>
                  <span className="font-medium text-white">{nombre(s.jugadorId)}</span>
                  <span className="ml-2 text-xs text-slate-500">{fecha(s.fechaSolicitud)}</span>
                </span>
                {esCapitan && (
                  <span className="flex gap-2">
                    <Boton onClick={() => accion(() => api.put(`/equipos/${id}/solicitudes/${s.jugadorId}/aceptar`), 'Solicitud aceptada')}>Aceptar</Boton>
                    <Boton variante="peligro" onClick={() => accion(() => api.put(`/equipos/${id}/solicitudes/${s.jugadorId}/rechazar`), 'Solicitud rechazada')}>Rechazar</Boton>
                  </span>
                )}
              </li>
            ))}
          </ul>
        )}
      </Tarjeta>

      <Tarjeta>
        <h2 className="mb-3 text-xl font-bold text-white">Historial de miembros</h2>
        {historial.length === 0 ? (
          <p className="text-slate-500">Sin historial.</p>
        ) : (
          <table className="w-full text-left text-sm">
            <thead className="text-slate-400">
              <tr><th className="py-1">Jugador</th><th>Rol</th><th>Ingreso</th><th>Salida</th></tr>
            </thead>
            <tbody>
              {historial.map((m, i) => (
                <tr key={i} className="border-t border-ink-700">
                  <td className="py-1.5 text-white">{nombre(m.jugadorId)}</td>
                  <td>{m.rol}</td>
                  <td>{fecha(m.fechaIngreso)}</td>
                  <td>{fecha(m.fechaSalida)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </Tarjeta>
    </div>
  )
}
