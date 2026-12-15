import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import api, { mensajeError } from '../lib/api'
import { useAuth } from '../lib/auth'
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
  const { usuario } = useAuth()
  // Posición del jugador con sesión (J-02): null = cargando, false = aún sin puntos.
  const [mia, setMia] = useState(null)
  // Al cambiar de tipo se alcanza a pedir con el id anterior: solo vale la última consulta.
  const ultima = useRef('')

  const cargarMia = () => {
    if (!id || !usuario) return
    const clave = `${tipo}/${id}`
    ultima.current = clave
    api.get(`/rankings/${clave}/jugadores/${usuario.id}`)
      .then((r) => ultima.current === clave && setMia(r.data))
      .catch(() => ultima.current === clave && setMia(false))
  }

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
    cargarMia()
  }
  useEffect(cargar, [tipo, id, limite])

  // Recalcula el ranking desde MongoDB (requiere sesión)
  const reconstruir = async () => {
    setError('')
    setReconstruyendo(true)
    try {
      const r = await api.post(`/rankings/${tipo}/${id}/reconstruir`, null, { params: { limite } })
      setFilas(r.data)
      cargarMia()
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
        {id && usuario && mia !== null && (
          <Tarjeta className="flex items-center justify-between">
            <span className="text-sm text-slate-400">Tu posición ({usuario.alias})</span>
            {mia ? (
              <span className="text-lg font-bold text-white">
                #{mia.posicion} <span className="text-sm font-normal text-slate-400">· {mia.puntos} pts</span>
              </span>
            ) : (
              <span className="text-sm text-slate-500">Aún sin puntos en este ranking</span>
            )}
          </Tarjeta>
        )}
        {!filas ? (
          id ? <Cargando /> : null
        ) : filas.length === 0 ? (
          <p className="py-10 text-center text-slate-500">Aún no hay puntos en este ranking.</p>
        ) : (
          <Tarjeta className="overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead className="text-slate-400">
                <tr><th className="p-2">#</th><th className="p-2">Jugador</th><th className="p-2 text-right">Puntos</th></tr>
              </thead>
              <tbody className="divide-y divide-ink-700">
                {filas.map((f) => (
                  <tr key={f.jugadorId}>
                    <td className="p-2 text-gold">{f.posicion}</td>
                    <td className="p-2">
                      <Link to={`/jugadores/${f.jugadorId}`} className="font-semibold text-white hover:text-accent-hover">{f.alias}</Link>
                    </td>
                    <td className="p-2 text-right text-slate-200">{f.puntos}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </Tarjeta>
        )}
        <p className="text-xs text-slate-500">3 puntos por victoria, 1 por empate, 0 por derrota.</p>
      </div>
    </div>
  )
}
