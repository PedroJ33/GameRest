import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { BarChart, Bar, XAxis, YAxis, Tooltip, ResponsiveContainer, CartesianGrid } from 'recharts'
import api, { mensajeError } from '../lib/api'
import { Titulo, Tarjeta, Aviso, Etiqueta, Cargando } from '../components/ui'

const RUTAS = ['jugadores', 'videojuegos', 'equipos', 'torneos']

export default function Dashboard() {
  const [datos, setDatos] = useState(null)
  const [error, setError] = useState('')

  useEffect(() => {
    Promise.all(RUTAS.map((r) => api.get(`/${r}`).then((x) => x.data)))
      .then(([jugadores, videojuegos, equipos, torneos]) => setDatos({ jugadores, videojuegos, equipos, torneos }))
      .catch((e) => setError(mensajeError(e)))
  }, [])

  if (error) return <Aviso>{error}</Aviso>
  if (!datos) return <Cargando />

  const porEstado = {}
  datos.torneos.forEach((t) => { porEstado[t.estado] = (porEstado[t.estado] || 0) + 1 })
  const grafica = Object.entries(porEstado).map(([estado, total]) => ({ estado, total }))
  const recientes = [...datos.torneos]
    .sort((a, b) => String(b.fechaInicio || '').localeCompare(String(a.fechaInicio || '')))
    .slice(0, 6)

  return (
    <div>
      <Titulo>Dashboard</Titulo>
      <div className="mb-6 grid grid-cols-2 gap-4 lg:grid-cols-4">
        {RUTAS.map((r) => (
          <Tarjeta key={r}>
            <p className="text-sm capitalize text-slate-400">{r}</p>
            <p className="text-4xl font-extrabold text-gold">{datos[r].length}</p>
          </Tarjeta>
        ))}
      </div>
      <div className="grid gap-4 lg:grid-cols-2">
        <Tarjeta>
          <h2 className="mb-3 font-bold text-white">Torneos por estado</h2>
          {grafica.length === 0 ? (
            <p className="text-slate-500">Sin torneos.</p>
          ) : (
            <ResponsiveContainer width="100%" height={240}>
              <BarChart data={grafica}>
                <CartesianGrid stroke="#334155" strokeDasharray="3 3" />
                <XAxis dataKey="estado" stroke="#94a3b8" fontSize={12} />
                <YAxis allowDecimals={false} stroke="#94a3b8" />
                <Tooltip />
                <Bar dataKey="total" fill="#a855f7" />
              </BarChart>
            </ResponsiveContainer>
          )}
        </Tarjeta>
        <Tarjeta>
          <h2 className="mb-3 font-bold text-white">Torneos recientes</h2>
          {recientes.length === 0 ? (
            <p className="text-slate-500">Sin torneos.</p>
          ) : (
            <ul className="divide-y divide-ink-700">
              {recientes.map((t) => (
                <li key={t.id} className="flex items-center justify-between py-2">
                  <Link to="/torneos" className="text-slate-200 hover:text-gold">{t.nombre}</Link>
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
