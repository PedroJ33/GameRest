import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { Bar, BarChart, CartesianGrid, Cell, Pie, PieChart, ResponsiveContainer, Tooltip, XAxis, YAxis, Legend } from 'recharts'
import api, { mensajeError } from '../lib/api'
import { Titulo, Subtitulo, Tarjeta, Aviso, Etiqueta, Metrica, Cargando } from '../components/ui'
import { GRISES, SERIE, SERIE_2, REJILLA, EJE, TOOLTIP, LEYENDA } from '../lib/grafica'

const hoy = () => new Date().toISOString().slice(0, 10)

// Cada consulta falla por separado: una gráfica sin datos no deja el dashboard en blanco.
const pedir = (ruta, params) => api.get(ruta, { params }).then((r) => r.data)

function Grafica({ titulo, descripcion, vacio, children }) {
  return (
    <Tarjeta>
      <Subtitulo className="mb-3">{titulo}</Subtitulo>
      {vacio ? (
        <p className="text-mid-gray">Sin datos todavía.</p>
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

  return (
    <div>
      <Titulo>Dashboard</Titulo>
      <div className="mb-6 grid grid-cols-2 gap-4 lg:grid-cols-5">
        {kpis.map(([nombre, valor]) => (
          <Tarjeta key={nombre}>
            <Metrica etiqueta={nombre} valor={valor} />
          </Tarjeta>
        ))}
      </div>

      <div className="grid gap-4 lg:grid-cols-2">
        <Grafica titulo="Jugadores con más victorias" vacio={d.top.length === 0}
          descripcion={`Victorias de los ${d.top.length} mejores jugadores: ${d.top.map((j) => `${j.alias} ${j.victorias}`).join(', ')}`}>
          <BarChart data={d.top} layout="vertical" margin={{ left: 16 }}>
            <CartesianGrid {...REJILLA} horizontal={false} />
            <XAxis type="number" allowDecimals={false} {...EJE} />
            <YAxis type="category" dataKey="alias" width={96} {...EJE} />
            <Tooltip {...TOOLTIP} />
            <Legend {...LEYENDA} />
            <Bar dataKey="victorias" name="Victorias" fill={SERIE} radius={[0, 4, 4, 0]} isAnimationActive={false} />
            <Bar dataKey="derrotas" name="Derrotas" fill={SERIE_2} radius={[0, 4, 4, 0]} isAnimationActive={false} />
          </BarChart>
        </Grafica>

        <Grafica titulo="Videojuegos más populares" vacio={d.juegos.length === 0}
          descripcion={`Partidas por videojuego: ${d.juegos.map((j) => `${j.titulo} ${j.partidas}`).join(', ')}`}>
          <BarChart data={d.juegos}>
            <CartesianGrid {...REJILLA} />
            <XAxis dataKey="titulo" {...EJE} interval={0} tickFormatter={(t) => (t.length > 11 ? `${t.slice(0, 10)}…` : t)} />
            <YAxis allowDecimals={false} {...EJE} />
            <Tooltip {...TOOLTIP} />
            <Legend {...LEYENDA} />
            <Bar dataKey="partidas" name="Partidas" fill={SERIE} radius={[4, 4, 0, 0]} isAnimationActive={false} />
            <Bar dataKey="jugadoresUnicos" name="Jugadores" fill={SERIE_2} radius={[4, 4, 0, 0]} isAnimationActive={false} />
          </BarChart>
        </Grafica>

        <Grafica titulo="Partidas por género" vacio={d.generos.length === 0}
          descripcion={`Partidas por género: ${d.generos.map((g) => `${g.genero} ${g.partidas}`).join(', ')}`}>
          <PieChart>
            <Pie data={d.generos} dataKey="partidas" nameKey="genero" innerRadius={55} outerRadius={95} paddingAngle={2} isAnimationActive={false}>
              {d.generos.map((g, i) => <Cell key={g.genero} fill={GRISES[i % GRISES.length]} stroke="#ffffff" />)}
            </Pie>
            <Tooltip {...TOOLTIP} />
            <Legend {...LEYENDA} />
          </PieChart>
        </Grafica>

        <Grafica titulo="Mejores equipos (efectividad)" vacio={d.mejoresEquipos.length === 0}
          descripcion={`Efectividad de los mejores equipos: ${d.mejoresEquipos.map((e) => `${e.nombre} ${e.efectividad}%`).join(', ')}`}>
          <BarChart data={d.mejoresEquipos} layout="vertical" margin={{ left: 16 }}>
            <CartesianGrid {...REJILLA} horizontal={false} />
            <XAxis type="number" domain={[0, 100]} unit="%" {...EJE} />
            <YAxis type="category" dataKey="nombre" width={110} {...EJE} />
            <Tooltip {...TOOLTIP} formatter={(v) => `${v}%`} />
            <Bar dataKey="efectividad" name="Efectividad" fill={SERIE} radius={[0, 4, 4, 0]} isAnimationActive={false} />
          </BarChart>
        </Grafica>

        <Grafica titulo="Torneos por estado" vacio={torneosPorEstado.length === 0}
          descripcion={`Torneos por estado: ${torneosPorEstado.map((t) => `${t.estado} ${t.total}`).join(', ')}`}>
          <BarChart data={torneosPorEstado}>
            <CartesianGrid {...REJILLA} />
            <XAxis dataKey="estado" {...EJE} />
            <YAxis allowDecimals={false} {...EJE} />
            <Tooltip {...TOOLTIP} />
            <Bar dataKey="total" name="Torneos" fill={SERIE} radius={[4, 4, 0, 0]} isAnimationActive={false} />
          </BarChart>
        </Grafica>

        <Tarjeta>
          <Subtitulo className="mb-3">Torneos recientes</Subtitulo>
          {recientes.length === 0 ? (
            <p className="text-mid-gray">Sin torneos.</p>
          ) : (
            <ul className="divide-y divide-hairline">
              {recientes.map((t) => (
                <li key={t.id} className="flex items-center justify-between py-2.5">
                  <Link to={`/torneos/${t.id}`} className="text-ink underline-offset-4 hover:underline">{t.nombre}</Link>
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
