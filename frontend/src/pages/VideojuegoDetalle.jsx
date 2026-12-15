import { useCallback, useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { api, mensajeError } from '../lib/api'
import { useAuth } from '../lib/auth'
import { Titulo, Tarjeta, Boton, Selector, Aviso, Etiqueta, Cargando } from '../components/ui'

const Estrellas = ({ n }) => <span className="text-gold">{'★'.repeat(n)}{'☆'.repeat(5 - n)}</span>

export default function VideojuegoDetalle() {
  const { id } = useParams()
  const navigate = useNavigate()
  const { usuario } = useAuth()
  const [juego, setJuego] = useState(null)
  const [datos, setDatos] = useState(null)
  const [orden, setOrden] = useState('fecha')
  const [error, setError] = useState('')
  const [editando, setEditando] = useState(null) // id de reseña en edición o null
  const [calificacion, setCalificacion] = useState(5)
  const [comentario, setComentario] = useState('')

  const cargarResenas = useCallback(() => {
    api.get(`/videojuegos/${id}/resenas`, { params: { orden } })
      .then((r) => setDatos(r.data)).catch((e) => setError(mensajeError(e)))
  }, [id, orden])

  useEffect(() => {
    api.get(`/videojuegos/${id}`).then((r) => setJuego(r.data)).catch((e) => setError(mensajeError(e)))
  }, [id])
  useEffect(() => { cargarResenas() }, [cargarResenas])

  const eliminarJuego = async () => {
    if (!confirm('¿Eliminar este videojuego?')) return
    try { await api.delete(`/videojuegos/${id}`); navigate('/videojuegos') } catch (e) { setError(mensajeError(e)) }
  }

  const enviar = async (e) => {
    e.preventDefault()
    setError('')
    const cuerpo = { calificacion: Number(calificacion), comentario }
    try {
      if (editando) await api.put(`/resenas/${editando}`, cuerpo)
      else await api.post(`/videojuegos/${id}/resenas`, cuerpo)
      cancelar()
      cargarResenas()
    } catch (err) { setError(mensajeError(err)) }
  }

  const cancelar = () => { setEditando(null); setCalificacion(5); setComentario('') }
  const editar = (r) => { setEditando(r.id); setCalificacion(r.calificacion); setComentario(r.comentario) }
  const borrar = async (rid) => {
    if (!confirm('¿Eliminar tu reseña?')) return
    try { await api.delete(`/resenas/${rid}`); cargarResenas() } catch (e) { setError(mensajeError(e)) }
  }

  if (!juego) return error ? <Aviso>{error}</Aviso> : <Cargando />

  return (
    <div className="max-w-3xl space-y-6">
      <Titulo accion={
        <div className="flex gap-2">
          <Link to={`/videojuegos/${id}/editar`} className="rounded-lg bg-ink-700 px-4 py-2 text-sm font-semibold text-slate-200 hover:bg-ink-700/70">Editar</Link>
          <Boton variante="peligro" onClick={eliminarJuego}>Eliminar</Boton>
        </div>
      }>{juego.titulo}</Titulo>

      <Tarjeta className="space-y-3 text-sm">
        <p><span className="text-slate-400">Género:</span> <span className="text-gold">{juego.genero}</span></p>
        {juego.desarrolladora && <p><span className="text-slate-400">Desarrolladora:</span> {juego.desarrolladora}</p>}
        {juego.fechaLanzamiento && <p><span className="text-slate-400">Lanzamiento:</span> {juego.fechaLanzamiento}</p>}
        {juego.steamAppId && <p><span className="text-slate-400">Steam App ID:</span> {juego.steamAppId}</p>}
        <div className="flex flex-wrap gap-1.5">{(juego.plataformas || []).map((p) => <Etiqueta key={p}>{p}</Etiqueta>)}</div>
        <div className="flex flex-wrap gap-1.5">{(juego.modos || []).map((m) => <Etiqueta key={m}>{m}</Etiqueta>)}</div>
        {juego.atributosEspecificos && Object.keys(juego.atributosEspecificos).length > 0 && (
          <ul className="text-slate-300">
            {Object.entries(juego.atributosEspecificos).map(([k, v]) => (
              <li key={k}><span className="text-slate-400">{k}:</span> {typeof v === 'object' ? JSON.stringify(v) : String(v)}</li>
            ))}
          </ul>
        )}
        {(juego.metricasPartida || []).length > 0 && (
          <p className="text-slate-300"><span className="text-slate-400">Métricas:</span> {juego.metricasPartida.map((m) => `${m.nombre} (${m.tipo || 'NUMERO'}${m.obligatoria ? ', obligatoria' : ''})`).join(' · ')}</p>
        )}
      </Tarjeta>

      <Aviso>{error}</Aviso>

      <section>
        <div className="mb-4 flex items-end justify-between gap-4">
          <h2 className="text-2xl font-extrabold text-white">
            Reseñas {datos && datos.promedio != null && <span className="ml-2 text-lg text-gold">{datos.promedio.toFixed(1)} ★ ({datos.total})</span>}
          </h2>
          <div className="w-44">
            <Selector etiqueta="Ordenar por" value={orden} onChange={(e) => setOrden(e.target.value)}>
              <option value="fecha">Fecha</option>
              <option value="calificacion">Calificación</option>
            </Selector>
          </div>
        </div>

        <Tarjeta className="mb-4">
          <form onSubmit={enviar} className="space-y-3">
            <Selector etiqueta={editando ? 'Editar mi reseña: calificación' : 'Calificación'} value={calificacion} onChange={(e) => setCalificacion(e.target.value)}>
              {[5, 4, 3, 2, 1].map((n) => <option key={n} value={n}>{n}</option>)}
            </Selector>
            <textarea required rows={3} placeholder="Comentario" value={comentario} onChange={(e) => setComentario(e.target.value)} className="w-full rounded-lg border border-ink-700 bg-ink-900 px-3 py-2 text-sm text-white outline-none focus:border-accent" />
            <div className="flex gap-2">
              <Boton type="submit">{editando ? 'Guardar cambios' : 'Publicar reseña'}</Boton>
              {editando && <Boton type="button" variante="secundario" onClick={cancelar}>Cancelar</Boton>}
            </div>
          </form>
        </Tarjeta>

        {!datos ? <Cargando /> : datos.resenas.length === 0 ? (
          <p className="py-6 text-center text-slate-500">Aún no hay reseñas.</p>
        ) : (
          <div className="space-y-3">
            {datos.resenas.map((r) => (
              <Tarjeta key={r.id}>
                <div className="flex items-center justify-between">
                  <Estrellas n={r.calificacion} />
                  <span className="text-xs text-slate-500">{r.fecha ? new Date(r.fecha).toLocaleDateString() : ''}</span>
                </div>
                <p className="mt-2 text-sm text-slate-200">{r.comentario}</p>
                <Link to={`/jugadores/${r.jugadorId}`} className="mt-2 block text-xs text-slate-400 hover:text-accent-hover">Ver autor</Link>
                {usuario?.id === r.jugadorId && (
                  <div className="mt-3 flex gap-2">
                    <Boton variante="secundario" onClick={() => editar(r)}>Editar</Boton>
                    <Boton variante="peligro" onClick={() => borrar(r.id)}>Eliminar</Boton>
                  </div>
                )}
              </Tarjeta>
            ))}
          </div>
        )}
      </section>
    </div>
  )
}
