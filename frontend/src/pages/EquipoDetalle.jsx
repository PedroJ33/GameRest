import { useCallback, useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { api, mensajeError } from '../lib/api'
import { useAuth } from '../lib/auth'
import { Aviso, Boton, Campo, Cargando, Etiqueta, Metrica, Selector, Subtitulo, Tarjeta, Titulo } from '../components/ui'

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
      <Titulo accion={<Link to="/equipos" className="text-sm text-mid-gray underline-offset-4 hover:text-ink hover:underline">← Equipos</Link>}>
        {equipo.nombre}
      </Titulo>
      <Aviso>{error}</Aviso>
      <Aviso tipo="ok">{ok}</Aviso>

      <Tarjeta>
        <div className="flex flex-wrap items-center gap-3">
          <Etiqueta>{equipo.tag}</Etiqueta>
          <span className="text-mid-gray">{equipo.pais}</span>
          <span className="text-mid-gray">Capitán: <span className="font-medium text-ink">{nombre(equipo.capitanId)}</span></span>
          <span className="text-mid-gray">Creado {fecha(equipo.fechaCreacion)}</span>
        </div>
        {usuario && !esMiembro && !yaSolicito && (
          <Boton className="mt-4" onClick={() => accion(() => api.post(`/equipos/${id}/solicitudes`), 'Solicitud enviada')}>
            Solicitar ingreso
          </Boton>
        )}
        {yaSolicito && <p className="mt-4 text-sm font-medium text-ink">Tu solicitud está pendiente.</p>}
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
              <Metrica etiqueta={k} valor={v ?? 0} />
            </Tarjeta>
          ))}
        </div>
      )}

      <Tarjeta>
        <Subtitulo className="mb-3">Miembros</Subtitulo>
        {activos.length === 0 && <p className="text-sm text-mid-gray">Sin miembros activos.</p>}
        <ul className="divide-y divide-hairline">
          {activos.map((m) => (
            <li key={m.jugadorId} className="flex flex-wrap items-center justify-between gap-2 py-2.5">
              <span>
                <Link to={`/jugadores/${m.jugadorId}`} className="font-medium text-ink underline-offset-4 hover:underline">{nombre(m.jugadorId)}</Link>
                <span className="ml-2 text-sm text-mid-gray">{m.rol}</span>
                <span className="ml-2 text-sm text-mid-gray">desde {fecha(m.fechaIngreso)}</span>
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
            className="mt-4 grid gap-3 border-t border-hairline pt-4 sm:grid-cols-3"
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
        <Subtitulo className="mb-3">Solicitudes de ingreso</Subtitulo>
        {pendientes.length === 0 ? (
          <p className="text-sm text-mid-gray">No hay solicitudes pendientes.</p>
        ) : (
          <ul className="divide-y divide-hairline">
            {pendientes.map((s) => (
              <li key={s.jugadorId} className="flex flex-wrap items-center justify-between gap-2 py-2.5">
                <span>
                  <span className="font-medium text-ink">{nombre(s.jugadorId)}</span>
                  <span className="ml-2 text-sm text-mid-gray">{fecha(s.fechaSolicitud)}</span>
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
        <Subtitulo className="mb-3">Historial de miembros</Subtitulo>
        {historial.length === 0 ? (
          <p className="text-sm text-mid-gray">Sin historial.</p>
        ) : (
          <table className="w-full text-left text-sm">
            <thead className="text-caption font-medium text-mid-gray uppercase">
              <tr><th className="py-2.5 font-medium">Jugador</th><th className="font-medium">Rol</th><th className="font-medium">Ingreso</th><th className="font-medium">Salida</th></tr>
            </thead>
            <tbody className="divide-y divide-hairline">
              {historial.map((m, i) => (
                <tr key={i}>
                  <td className="py-2.5 text-ink">{nombre(m.jugadorId)}</td>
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
