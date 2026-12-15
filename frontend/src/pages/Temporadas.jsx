import { useEffect, useMemo, useState } from 'react'
import api, { mensajeError } from '../lib/api'
import { Aviso, Boton, Campo, Cargando, Etiqueta, Selector, Subtitulo, Tarjeta, Titulo } from '../components/ui'

const VACIO = { nombre: '', fechaInicio: '', fechaFin: '' }
const metricas = (m) => Object.entries(m || {}).map(([k, v]) => `${k}: ${v}`).join(' · ') || '—'

// RF-25 / RF-26 / RF-27: temporadas y el resumen de rendimiento acumulado de cada una.
export default function Temporadas() {
  const [lista, setLista] = useState(null)
  const [form, setForm] = useState(null)
  const [error, setError] = useState('')
  const [ok, setOk] = useState('')
  const [abierta, setAbierta] = useState(null) // id de la temporada con resumen visible

  const cargar = () =>
    api.get('/temporadas').then((r) => setLista(r.data)).catch((e) => setError(mensajeError(e)))
  useEffect(() => { cargar() }, [])

  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value })

  const crear = async (e) => {
    e.preventDefault()
    setError(''); setOk('')
    try {
      await api.post('/temporadas', form)
      setForm(null)
      setOk('Temporada creada.')
      cargar()
    } catch (err) {
      setError(mensajeError(err))
    }
  }

  const cerrar = async (t) => {
    if (!window.confirm(`¿Cerrar "${t.nombre}"? Ya no admitirá nuevas partidas.`)) return
    setError(''); setOk('')
    try {
      await api.put(`/temporadas/${t.id}/cerrar`)
      setOk(`"${t.nombre}" cerrada.`)
      cargar()
    } catch (err) {
      setError(mensajeError(err))
    }
  }

  return (
    <div>
      <Titulo accion={!form && <Boton onClick={() => { setError(''); setOk(''); setForm(VACIO) }}>Nueva temporada</Boton>}>Temporadas</Titulo>
      <div className="space-y-4">
        <Aviso>{error}</Aviso>
        <Aviso tipo="ok">{ok}</Aviso>
        {form && (
          <Tarjeta>
            <form onSubmit={crear} className="grid gap-3 sm:grid-cols-3">
              <Campo etiqueta="Nombre" required value={form.nombre} onChange={set('nombre')} />
              <Campo etiqueta="Inicio" type="date" required value={form.fechaInicio} max={form.fechaFin || undefined} onChange={set('fechaInicio')} />
              <Campo etiqueta="Fin" type="date" required value={form.fechaFin} min={form.fechaInicio || undefined} onChange={set('fechaFin')} />
              <div className="flex gap-2 sm:col-span-3">
                <Boton type="submit">Crear</Boton>
                <Boton type="button" variante="secundario" onClick={() => setForm(null)}>Cancelar</Boton>
              </div>
            </form>
          </Tarjeta>
        )}
        {!lista ? (
          <Cargando />
        ) : lista.length === 0 ? (
          <p className="py-10 text-center text-mid-gray">No hay temporadas.</p>
        ) : (
          lista.map((t) => (
            <Tarjeta key={t.id}>
              <div className="flex flex-wrap items-center justify-between gap-3">
                <div>
                  <Subtitulo>{t.nombre}</Subtitulo>
                  <p className="text-sm text-mid-gray">{t.fechaInicio} → {t.fechaFin}</p>
                </div>
                <div className="flex flex-wrap items-center gap-2">
                  <Etiqueta>{t.estado}</Etiqueta>
                  <Boton variante="secundario" aria-expanded={abierta === t.id} onClick={() => setAbierta(abierta === t.id ? null : t.id)}>
                    {abierta === t.id ? 'Ocultar resumen' : 'Ver resumen'}
                  </Boton>
                  {t.estado === 'ACTIVA' && <Boton variante="peligro" onClick={() => cerrar(t)}>Cerrar</Boton>}
                </div>
              </div>
              {abierta === t.id && <Resumen temporadaId={t.id} />}
            </Tarjeta>
          ))
        )}
      </div>
    </div>
  )
}

// Resumen por jugador y videojuego (estadisticas_temporada), con filtro por videojuego.
function Resumen({ temporadaId }) {
  const [filas, setFilas] = useState(null)
  const [jugadores, setJugadores] = useState([])
  const [juegos, setJuegos] = useState([])
  const [juego, setJuego] = useState('')
  const [error, setError] = useState('')

  useEffect(() => {
    Promise.all([api.get(`/estadisticas-temporada/temporada/${temporadaId}`), api.get('/jugadores'), api.get('/videojuegos')])
      .then(([e, j, v]) => { setFilas(e.data); setJugadores(j.data); setJuegos(v.data) })
      .catch((err) => { setFilas([]); setError(mensajeError(err)) })
  }, [temporadaId])

  const alias = useMemo(() => Object.fromEntries(jugadores.map((j) => [j.id, j.alias])), [jugadores])
  const titulo = useMemo(() => Object.fromEntries(juegos.map((v) => [v.id, v.titulo])), [juegos])

  if (!filas) return <Cargando />
  const visibles = filas
    .filter((f) => !juego || f.videojuegoId === juego)
    .sort((a, b) => b.victorias - a.victorias || b.porcentajeVictorias - a.porcentajeVictorias)

  return (
    <div className="mt-4 space-y-3 border-t border-hairline pt-4">
      <Aviso>{error}</Aviso>
      <div className="w-full sm:w-64">
        <Selector etiqueta="Videojuego" value={juego} onChange={(e) => setJuego(e.target.value)}>
          <option value="">Todos</option>
          {juegos.map((v) => <option key={v.id} value={v.id}>{v.titulo}</option>)}
        </Selector>
      </div>
      {visibles.length === 0 ? (
        <p className="text-sm text-mid-gray">Aún no hay estadísticas en esta temporada.</p>
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="text-caption font-medium uppercase text-mid-gray">
              <tr>
                <th className="px-2 py-2.5">Jugador</th><th className="px-2 py-2.5">Videojuego</th><th className="px-2 py-2.5">Partidas</th><th className="px-2 py-2.5">V</th><th className="px-2 py-2.5">D</th>
                <th className="px-2 py-2.5">% victorias</th><th className="px-2 py-2.5">Habilidad</th><th className="px-2 py-2.5">Métricas promedio</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-hairline">
              {visibles.map((f) => (
                <tr key={f.id}>
                  <td className="px-2 py-2.5 font-semibold text-ink">{alias[f.jugadorId] || f.jugadorId}</td>
                  <td className="px-2 py-2.5">{titulo[f.videojuegoId] || f.videojuegoId}</td>
                  <td className="px-2 py-2.5">{f.partidasJugadas}</td><td className="px-2 py-2.5">{f.victorias}</td><td className="px-2 py-2.5">{f.derrotas}</td>
                  <td className="px-2 py-2.5">{f.porcentajeVictorias}%</td>
                  <td className="px-2 py-2.5 font-semibold text-ink tabular-nums">{f.puntajeHabilidad ?? '—'}</td>
                  <td className="px-2 py-2.5 text-mid-gray">{metricas(f.metricasPromedio)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  )
}
