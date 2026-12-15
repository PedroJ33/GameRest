import { useEffect, useState } from 'react'
import { Bar, CartesianGrid, ComposedChart, Legend, Line, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import api, { mensajeError } from '../lib/api'
import { Aviso, Cargando, Selector, Subtitulo, Tarjeta } from './ui'
import { EJE, LEYENDA, REJILLA, SERIE, SERIE_2, TOOLTIP } from '../lib/grafica'

const metricas = (m) => Object.entries(m || {}).map(([k, v]) => `${k}: ${v}`).join(' · ') || '—'
const variacion = (v) => (v == null ? '—' : `${v > 0 ? '+' : ''}${v}%`)

// RF-28 / RF-47: rendimiento del jugador temporada a temporada, con filtro por videojuego.
export default function EvolucionJugador({ jugadorId }) {
  const [juegos, setJuegos] = useState([])
  const [juego, setJuego] = useState('')
  const [datos, setDatos] = useState(null)
  const [error, setError] = useState('')

  useEffect(() => {
    api.get('/videojuegos').then((r) => setJuegos(r.data)).catch((e) => setError(mensajeError(e)))
  }, [])

  useEffect(() => {
    setDatos(null)
    setError('')
    api.get(`/jugadores/${jugadorId}/evolucion`, { params: juego ? { videojuego: juego } : {} })
      .then((r) => setDatos(r.data.temporadas))
      .catch((e) => { setDatos([]); setError(mensajeError(e)) })
  }, [jugadorId, juego])

  const hayPuntaje = (datos || []).some((t) => t.puntajeHabilidad != null)

  return (
    <Tarjeta>
      <div className="mb-4 flex flex-wrap items-end justify-between gap-3">
        <Subtitulo>Evolución por temporada</Subtitulo>
        <div className="w-full sm:w-64">
          <Selector etiqueta="Videojuego" value={juego} onChange={(e) => setJuego(e.target.value)}>
            <option value="">Todos</option>
            {juegos.map((v) => <option key={v.id} value={v.id}>{v.titulo}</option>)}
          </Selector>
        </div>
      </div>
      <Aviso>{error}</Aviso>
      {!datos ? (
        !error && <Cargando />
      ) : datos.length === 0 ? (
        <p className="text-sm text-mid-gray">Sin partidas registradas{juego ? ' en este videojuego' : ''}.</p>
      ) : (
        <>
          <div role="img" aria-label="Gráfica de porcentaje de victorias y puntaje de habilidad por temporada">
            <ResponsiveContainer width="100%" height={260}>
              <ComposedChart data={datos}>
                <CartesianGrid {...REJILLA} />
                <XAxis dataKey="nombre" {...EJE} />
                <YAxis yAxisId="pct" domain={[0, 100]} unit="%" {...EJE} />
                <YAxis yAxisId="hab" orientation="right" {...EJE} hide={!hayPuntaje} />
                <Tooltip {...TOOLTIP} />
                <Legend {...LEYENDA} />
                <Bar yAxisId="pct" dataKey="porcentajeVictorias" name="% victorias" fill={SERIE_2} radius={[4, 4, 0, 0]} maxBarSize={64} isAnimationActive={false} />
                <Line yAxisId="hab" type="monotone" dataKey="puntajeHabilidad" name="Puntaje de habilidad" stroke={SERIE} strokeWidth={2} connectNulls isAnimationActive={false} />
              </ComposedChart>
            </ResponsiveContainer>
          </div>
          <div className="mt-4 overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead className="text-caption font-medium uppercase text-mid-gray">
                <tr>
                  <th className="px-2 py-2.5">Temporada</th><th className="px-2 py-2.5">Partidas</th><th className="px-2 py-2.5">V</th><th className="px-2 py-2.5">E</th><th className="px-2 py-2.5">D</th>
                  <th className="px-2 py-2.5">% victorias</th><th className="px-2 py-2.5">Variación</th><th className="px-2 py-2.5">Habilidad</th><th className="px-2 py-2.5">Métricas promedio</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-hairline">
                {datos.map((t) => (
                  <tr key={t.temporadaId}>
                    <td className="px-2 py-2.5 font-semibold text-ink">{t.nombre}</td>
                    <td className="px-2 py-2.5">{t.partidas}</td><td className="px-2 py-2.5">{t.victorias}</td><td className="px-2 py-2.5">{t.empates}</td><td className="px-2 py-2.5">{t.derrotas}</td>
                    <td className="px-2 py-2.5">{t.porcentajeVictorias}%</td>
                    <td className={`px-2 py-2.5 ${t.variacionPorcentaje > 0 ? 'text-ink' : t.variacionPorcentaje < 0 ? 'text-mid-gray' : ''}`}>{variacion(t.variacionPorcentaje)}</td>
                    <td className="px-2 py-2.5 font-semibold text-ink tabular-nums">{t.puntajeHabilidad ?? '—'}</td>
                    <td className="px-2 py-2.5 text-mid-gray">{metricas(t.metricasPromedio)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </>
      )}
    </Tarjeta>
  )
}
