import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import api, { mensajeError } from '../lib/api'
import { Titulo, Tarjeta, Boton, Selector, Aviso, Cargando } from '../components/ui'

// Fuente de cada tipo de ranking (J-02): ruta de la lista y campo que se muestra.
const TIPOS = {
  videojuego: { etiqueta: 'Videojuego', ruta: '/videojuegos', texto: (x) => x.titulo },
  temporada: { etiqueta: 'Temporada', ruta: '/temporadas', texto: (x) => x.nombre },
  torneo: { etiqueta: 'Torneo', ruta: '/torneos', texto: (x) => x.nombre },
}

export default function Rankings() {
  const [tipo, setTipo] = useState('videojuego')
  const [opciones, setOpciones] = useState([])
  const [id, setId] = useState('')
  const [limite, setLimite] = useState(10)
  const [filas, setFilas] = useState(null)
  const [error, setError] = useState('')
  const [reconstruyendo, setReconstruyendo] = useState(false)

  useEffect(() => {
    setOpciones([])
    setId('')
    setFilas(null)
    api.get(TIPOS[tipo].ruta)
      .then((r) => {
        setOpciones(r.data)
        setId(r.data[0]?.id || '')
      })
      .catch((e) => setError(mensajeError(e)))
  }, [tipo])

  const cargar = () => {
    if (!id) return
    setError('')
    api.get(`/rankings/${tipo}/${id}`, { params: { limite } })
      .then((r) => setFilas(r.data))
      .catch((e) => { setFilas([]); setError(mensajeError(e)) })
  }
  useEffect(cargar, [tipo, id, limite])

  // Recalcula el ranking desde MongoDB (requiere sesión)
  const reconstruir = async () => {
    setError('')
    setReconstruyendo(true)
    try {
      const r = await api.post(`/rankings/${tipo}/${id}/reconstruir`, null, { params: { limite } })
      setFilas(r.data)
    } catch (e) {
      setError(mensajeError(e))
    } finally {
      setReconstruyendo(false)
    }
  }

  return (
    <div>
      <Titulo>Rankings en vivo</Titulo>
      <div className="space-y-4">
        <Tarjeta className="grid gap-3 sm:grid-cols-4">
          <Selector etiqueta="Ranking por" value={tipo} onChange={(e) => setTipo(e.target.value)}>
            {Object.entries(TIPOS).map(([k, t]) => <option key={k} value={k}>{t.etiqueta}</option>)}
          </Selector>
          <div className="sm:col-span-2">
            <Selector etiqueta={TIPOS[tipo].etiqueta} value={id} onChange={(e) => setId(e.target.value)}>
              {opciones.map((o) => <option key={o.id} value={o.id}>{TIPOS[tipo].texto(o)}</option>)}
            </Selector>
          </div>
          <Selector etiqueta="Mostrar" value={limite} onChange={(e) => setLimite(Number(e.target.value))}>
            {[10, 25, 50].map((n) => <option key={n} value={n}>Top {n}</option>)}
          </Selector>
        </Tarjeta>
        <div className="flex gap-2">
          <Boton variante="secundario" onClick={cargar} disabled={!id}>Actualizar</Boton>
          <Boton variante="secundario" onClick={reconstruir} disabled={!id || reconstruyendo}>
            {reconstruyendo ? 'Recalculando…' : 'Reconstruir desde MongoDB'}
          </Boton>
        </div>
        <Aviso>{error}</Aviso>
        {!filas ? (
          id ? <Cargando /> : null
        ) : filas.length === 0 ? (
          <p className="py-10 text-center text-mid-gray">Aún no hay puntos en este ranking.</p>
        ) : (
          <Tarjeta className="overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead className="text-caption font-medium uppercase text-mid-gray">
                <tr><th className="px-2 py-2.5">#</th><th className="px-2 py-2.5">Jugador</th><th className="px-2 py-2.5 text-right">Puntos</th></tr>
              </thead>
              <tbody className="divide-y divide-hairline">
                {filas.map((f) => (
                  <tr key={f.jugadorId}>
                    <td className="px-2 py-2.5 font-semibold text-ink tabular-nums">{f.posicion}</td>
                    <td className="px-2 py-2.5">
                      <Link to={`/jugadores/${f.jugadorId}`} className="font-semibold text-ink underline-offset-4 hover:underline">{f.alias}</Link>
                    </td>
                    <td className="px-2 py-2.5 text-right text-ink">{f.puntos}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </Tarjeta>
        )}
        <p className="text-sm text-mid-gray">3 puntos por victoria, 1 por empate, 0 por derrota.</p>
      </div>
    </div>
  )
}
