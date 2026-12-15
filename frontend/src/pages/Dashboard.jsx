import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { Bar, BarChart, CartesianGrid, Cell, Pie, PieChart, ResponsiveContainer, Tooltip, XAxis, YAxis, Legend } from 'recharts'
import api, { mensajeError } from '../lib/api'
import { Titulo, Tarjeta, Aviso, Etiqueta, Cargando } from '../components/ui'

const COLORES = ['#8b5cf6', '#fbbf24', '#22d3ee', '#34d399', '#f472b6', '#fb923c']
const TOOLTIP = { contentStyle: { background: '#17142a', border: '1px solid #241f3f', borderRadius: 8 }, itemStyle: { color: '#e2e8f0' }, labelStyle: { color: '#fbbf24' }, cursor: { fill: '#241f3f55' } }
const hoy = () => new Date().toISOString().slice(0, 10)

// Cada consulta falla por separado: una gráfica sin datos no deja el dashboard en blanco.
const pedir = (ruta, params) => api.get(ruta, { params }).then((r) => r.data)

function Grafica({ titulo, descripcion, vacio, children }) {
  return (
    <Tarjeta>
      <h2 className="mb-3 font-bold text-white">{titulo}</h2>
      {vacio ? (
        <p className="text-slate-500">Sin datos todavía.</p>
      ) : (
        <div role="img" aria-label={descripcion}>
          <ResponsiveContainer width="100%" height={260}>{children}</ResponsiveContainer>
        </div>
      )}
    </Tarjeta>
  )
}

export default function Dashboard() {
  const [d, setD] = useState(null)
  const [error, setError] = useState('')

  useEffect(() => {
    Promise.all([
      pedir('/jugadores'), pedir('/videojuegos'), pedir('/equipos'), pedir('/torneos'),
      pedir('/reportes/partidas', { desde: '2000-01-01', hasta: hoy(), tamano: 1 }).catch(() => null),
      pedir('/reportes/top-victorias', { limite: 5 }).catch(() => []),
      pedir('/reportes/juegos-populares', { limite: 6 }).catch(() => []),
      pedir('/reportes/estadisticas-genero').catch(() => []),
      pedir('/reportes/mejores-equipos', { limite: 5 }).catch(() => []),
    ])
      .then(([jugadores, videojuegos, equipos, torneos, partidas, top, juegos, generos, mejoresEquipos]) =>
        setD({ jugadores, videojuegos, equipos, torneos, partidas: partidas?.totalElementos ?? null, top, juegos, generos, mejoresEquipos }))
      .catch((e) => setError(mensajeError(e)))
  }, [])

  if (error) return <Aviso>{error}</Aviso>
  if (!d) return <Cargando />

  const porEstado = {}
  d.torneos.forEach((t) => { porEstado[t.estado] = (porEstado[t.estado] || 0) + 1 })
  const torneosPorEstado = Object.entries(porEstado).map(([estado, total]) => ({ estado, total }))
  const recientes = [...d.torneos]
    .sort((a, b) => String(b.fechaInicio || '').localeCompare(String(a.fechaInicio || '')))
    .slice(0, 6)

  const kpis = [
    ['Jugadores', d.jugadores.length], ['Videojuegos', d.videojuegos.length], ['Equipos', d.equipos.length],
    ['Torneos', d.torneos.length], ['Partidas', d.partidas ?? '—'],
  ]
  const eje = { stroke: '#94a3b8', fontSize: 12 }

  return (
    <div>
      <Titulo>Dashboard</Titulo>
      <div className="mb-6 grid grid-cols-2 gap-4 lg:grid-cols-5">
        {kpis.map(([nombre, valor]) => (
          <Tarjeta key={nombre}>
            <p className="text-sm text-slate-400">{nombre}</p>
            <p className="text-4xl font-extrabold text-gold">{valor}</p>
          </Tarjeta>
        ))}
      </div>

      <div className="grid gap-4 lg:grid-cols-2">
        <Grafica titulo="Jugadores con más victorias" vacio={d.top.length === 0}
          descripcion={`Victorias de los ${d.top.length} mejores jugadores: ${d.top.map((j) => `${j.alias} ${j.victorias}`).join(', ')}`}>
          <BarChart data={d.top} layout="vertical" margin={{ left: 16 }}>
            <CartesianGrid stroke="#334155" strokeDasharray="3 3" horizontal={false} />
            <XAxis type="number" allowDecimals={false} {...eje} />
            <YAxis type="category" dataKey="alias" width={96} {...eje} />
            <Tooltip {...TOOLTIP} />
            <Legend />
            <Bar dataKey="victorias" name="Victorias" fill="#8b5cf6" isAnimationActive={false} />
            <Bar dataKey="derrotas" name="Derrotas" fill="#475569" isAnimationActive={false} />
          </BarChart>
        </Grafica>

        <Grafica titulo="Videojuegos más populares" vacio={d.juegos.length === 0}
          descripcion={`Partidas por videojuego: ${d.juegos.map((j) => `${j.titulo} ${j.partidas}`).join(', ')}`}>
          <BarChart data={d.juegos}>
            <CartesianGrid stroke="#334155" strokeDasharray="3 3" />
            <XAxis dataKey="titulo" {...eje} interval={0} tickFormatter={(t) => (t.length > 11 ? `${t.slice(0, 10)}…` : t)} />
            <YAxis allowDecimals={false} {...eje} />
            <Tooltip {...TOOLTIP} />
            <Legend />
            <Bar dataKey="partidas" name="Partidas" fill="#fbbf24" isAnimationActive={false} />
            <Bar dataKey="jugadoresUnicos" name="Jugadores" fill="#22d3ee" isAnimationActive={false} />
          </BarChart>
        </Grafica>

        <Grafica titulo="Partidas por género" vacio={d.generos.length === 0}
          descripcion={`Partidas por género: ${d.generos.map((g) => `${g.genero} ${g.partidas}`).join(', ')}`}>
          <PieChart>
            <Pie data={d.generos} dataKey="partidas" nameKey="genero" innerRadius={55} outerRadius={95} paddingAngle={2} isAnimationActive={false}>
              {d.generos.map((g, i) => <Cell key={g.genero} fill={COLORES[i % COLORES.length]} stroke="#17142a" />)}
            </Pie>
            <Tooltip {...TOOLTIP} />
            <Legend />
          </PieChart>
        </Grafica>

        <Grafica titulo="Mejores equipos (efectividad)" vacio={d.mejoresEquipos.length === 0}
          descripcion={`Efectividad de los mejores equipos: ${d.mejoresEquipos.map((e) => `${e.nombre} ${e.efectividad}%`).join(', ')}`}>
          <BarChart data={d.mejoresEquipos} layout="vertical" margin={{ left: 16 }}>
            <CartesianGrid stroke="#334155" strokeDasharray="3 3" horizontal={false} />
            <XAxis type="number" domain={[0, 100]} unit="%" {...eje} />
            <YAxis type="category" dataKey="nombre" width={110} {...eje} />
            <Tooltip {...TOOLTIP} formatter={(v) => `${v}%`} />
            <Bar dataKey="efectividad" name="Efectividad" fill="#34d399" isAnimationActive={false} />
          </BarChart>
        </Grafica>

        <Grafica titulo="Torneos por estado" vacio={torneosPorEstado.length === 0}
          descripcion={`Torneos por estado: ${torneosPorEstado.map((t) => `${t.estado} ${t.total}`).join(', ')}`}>
          <BarChart data={torneosPorEstado}>
            <CartesianGrid stroke="#334155" strokeDasharray="3 3" />
            <XAxis dataKey="estado" {...eje} />
            <YAxis allowDecimals={false} {...eje} />
            <Tooltip {...TOOLTIP} />
            <Bar dataKey="total" name="Torneos" fill="#a855f7" isAnimationActive={false} />
          </BarChart>
        </Grafica>

        <Tarjeta>
          <h2 className="mb-3 font-bold text-white">Torneos recientes</h2>
          {recientes.length === 0 ? (
            <p className="text-slate-500">Sin torneos.</p>
          ) : (
            <ul className="divide-y divide-ink-700">
              {recientes.map((t) => (
                <li key={t.id} className="flex items-center justify-between py-2">
                  <Link to={`/torneos/${t.id}`} className="text-slate-200 hover:text-gold">{t.nombre}</Link>
                  <Etiqueta>{t.estado}</Etiqueta>
                </li>
              ))}
            </ul>
          )}
        </Tarjeta>
      </div>
    </div>
  )
}
