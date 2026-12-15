import { useEffect, useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { api, mensajeError } from '../lib/api'
import { Titulo, Tarjeta, Selector, Aviso, Etiqueta, Cargando } from '../components/ui'

export default function Videojuegos() {
  const [juegos, setJuegos] = useState(null)
  const [error, setError] = useState('')
  const [genero, setGenero] = useState('')
  const [plataforma, setPlataforma] = useState('')

  useEffect(() => {
    api.get('/videojuegos').then((r) => setJuegos(r.data)).catch((e) => { setError(mensajeError(e)); setJuegos([]) })
  }, [])

  const generos = useMemo(() => [...new Set((juegos || []).map((j) => j.genero))].sort(), [juegos])
  const plataformas = useMemo(() => [...new Set((juegos || []).flatMap((j) => j.plataformas || []))].sort(), [juegos])
  const visibles = (juegos || []).filter(
    (j) => (!genero || j.genero === genero) && (!plataforma || (j.plataformas || []).includes(plataforma)),
  )

  return (
    <div>
      <Titulo accion={<Link to="/videojuegos/nuevo" className="rounded-lg bg-accent px-4 py-2 text-sm font-semibold text-white hover:bg-accent-hover">Nuevo</Link>}>
        Videojuegos
      </Titulo>
      <div className="mb-5 grid max-w-md grid-cols-2 gap-3">
        <Selector etiqueta="Género" value={genero} onChange={(e) => setGenero(e.target.value)}>
          <option value="">Todos</option>
          {generos.map((g) => <option key={g}>{g}</option>)}
        </Selector>
        <Selector etiqueta="Plataforma" value={plataforma} onChange={(e) => setPlataforma(e.target.value)}>
          <option value="">Todas</option>
          {plataformas.map((p) => <option key={p}>{p}</option>)}
        </Selector>
      </div>
      <Aviso>{error}</Aviso>
      {juegos === null ? <Cargando /> : visibles.length === 0 ? (
        <p className="py-10 text-center text-slate-500">No hay videojuegos.</p>
      ) : (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {visibles.map((j) => (
            <Link key={j.id} to={`/videojuegos/${j.id}`}>
              <Tarjeta className="h-full hover:border-accent">
                <h2 className="text-lg font-bold text-white">{j.titulo}</h2>
                <p className="mb-3 text-sm text-gold">{j.genero}</p>
                <div className="flex flex-wrap gap-1.5">
                  {(j.plataformas || []).map((p) => <Etiqueta key={p}>{p}</Etiqueta>)}
                </div>
                {j.desarrolladora && <p className="mt-3 text-sm text-slate-400">{j.desarrolladora}</p>}
              </Tarjeta>
            </Link>
          ))}
        </div>
      )}
    </div>
  )
}
