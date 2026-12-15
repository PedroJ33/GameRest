import { useCallback, useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import api, { mensajeError } from '../lib/api'
import { useAuth } from '../lib/auth'
import EvolucionJugador from '../components/EvolucionJugador'
import { Aviso, Boton, Campo, Cargando, Etiqueta, Tarjeta, Titulo } from '../components/ui'

const lista = (t) => t.split(',').map((s) => s.trim()).filter(Boolean)

function Dato({ etiqueta, valor }) {
  return (
    <div>
      <p className="text-2xl font-extrabold text-gold">{Math.round((valor ?? 0) * 100) / 100}</p>
      <p className="text-xs text-slate-400">{etiqueta}</p>
    </div>
  )
}

function ListaJugadores({ titulo, jugadores }) {
  return (
    <Tarjeta>
      <h3 className="mb-2 font-bold text-white">{titulo} ({jugadores.length})</h3>
      {jugadores.length === 0 ? (
        <p className="text-sm text-slate-500">Nadie por ahora.</p>
      ) : (
        <ul className="space-y-1 text-sm">
          {jugadores.map((j) => (
            <li key={j.id}>
              <Link className="text-accent-hover hover:underline" to={`/jugadores/${j.id}`}>{j.alias}</Link>
            </li>
          ))}
        </ul>
      )}
    </Tarjeta>
  )
}

export default function JugadorPerfil() {
  const { id } = useParams()
  const { usuario } = useAuth()
  const [jugador, setJugador] = useState(null)
  const [catalogo, setCatalogo] = useState([])
  const [siguiendo, setSiguiendo] = useState([])
  const [seguidores, setSeguidores] = useState([])
  const [error, setError] = useState('')
  const [ok, setOk] = useState('')
  const [editando, setEditando] = useState(false)
  const [form, setForm] = useState({})

  const esPropio = usuario?.id === id
  const loSigo = seguidores.some((s) => s.id === usuario?.id)

  const cargar = useCallback(async () => {
    setError('')
    try {
      const [j, l, a, b] = await Promise.all([
        api.get(`/jugadores/${id}`),
        api.get('/logros'),
        api.get(`/jugadores/${id}/siguiendo`),
        api.get(`/jugadores/${id}/seguidores`),
      ])
      setJugador(j.data)
      setCatalogo(l.data)
      setSiguiendo(a.data)
      setSeguidores(b.data)
    } catch (e) {
      setError(mensajeError(e))
    }
  }, [id])

  useEffect(() => {
    setJugador(null)
    setEditando(false)
    cargar()
  }, [cargar])

  const alternarSeguir = async () => {
    setError('')
    try {
      if (loSigo) await api.delete(`/jugadores/${id}/seguir`)
      else await api.post(`/jugadores/${id}/seguir`)
      const { data } = await api.get(`/jugadores/${id}/seguidores`)
      setSeguidores(data)
    } catch (e) {
      setError(mensajeError(e))
    }
  }

  const abrirEdicion = () => {
    setForm({
      alias: jugador.alias || '',
      correo: jugador.correo || '',
      pais: jugador.pais || '',
      plataformas: (jugador.plataformas || []).join(', '),
      generosFavoritos: (jugador.generosFavoritos || []).join(', '),
      password: '',
    })
    setOk('')
    setEditando(true)
  }

  const guardar = async (ev) => {
    ev.preventDefault()
    setError('')
    const cuerpo = {
      alias: form.alias,
      correo: form.correo,
      pais: form.pais,
      plataformas: lista(form.plataformas),
      generosFavoritos: lista(form.generosFavoritos),
    }
    if (form.password) cuerpo.password = form.password
    try {
      await api.put(`/jugadores/${id}`, cuerpo)
      setEditando(false)
      setOk('Perfil actualizado')
      cargar()
    } catch (e) {
      setError(mensajeError(e))
    }
  }

  const campo = (k) => ({ value: form[k] ?? '', onChange: (e) => setForm({ ...form, [k]: e.target.value }) })

  if (!jugador) return error ? <Aviso>{error}</Aviso> : <Cargando />

  const est = jugador.estadisticas || {}
  const nombreLogro = (logroId) => catalogo.find((l) => l.id === logroId)

  return (
    <div className="space-y-6">
      <Titulo
        accion={
          esPropio ? (
            !editando && <Boton variante="secundario" onClick={abrirEdicion}>Editar perfil</Boton>
          ) : usuario ? (
            <Boton variante={loSigo ? 'secundario' : 'primario'} onClick={alternarSeguir}>
              {loSigo ? 'Dejar de seguir' : 'Seguir'}
            </Boton>
          ) : null
        }
      >
        {jugador.alias}
      </Titulo>
      <Aviso>{error}</Aviso>
      <Aviso tipo="ok">{ok}</Aviso>

      {editando ? (
        <Tarjeta>
          <form onSubmit={guardar} className="grid gap-4 md:grid-cols-2">
            <Campo etiqueta="Alias" required {...campo('alias')} />
            <Campo etiqueta="Correo" type="email" required {...campo('correo')} />
            <Campo etiqueta="País" {...campo('pais')} />
            <Campo etiqueta="Nueva contraseña (opcional)" type="password" {...campo('password')} />
            <Campo etiqueta="Plataformas (separadas por coma)" {...campo('plataformas')} />
            <Campo etiqueta="Géneros favoritos (separados por coma)" {...campo('generosFavoritos')} />
            <div className="flex gap-2 md:col-span-2">
              <Boton type="submit">Guardar</Boton>
              <Boton type="button" variante="secundario" onClick={() => setEditando(false)}>Cancelar</Boton>
            </div>
          </form>
        </Tarjeta>
      ) : (
        <Tarjeta>
          <p className="text-slate-300">{jugador.pais || 'Sin país'}{jugador.correo ? ` · ${jugador.correo}` : ''}</p>
          <div className="mt-3 flex flex-wrap gap-1">
            {(jugador.plataformas || []).map((p) => <Etiqueta key={p}>{p}</Etiqueta>)}
            {(jugador.generosFavoritos || []).map((g) => <Etiqueta key={g}>{g}</Etiqueta>)}
          </div>
        </Tarjeta>
      )}

      <Tarjeta>
        <h2 className="mb-4 text-lg font-bold text-white">Estadísticas</h2>
        <div className="grid grid-cols-2 gap-4 sm:grid-cols-4 lg:grid-cols-7">
          <Dato etiqueta="Nivel" valor={est.nivel} />
          <Dato etiqueta="Partidas" valor={est.partidasJugadas} />
          <Dato etiqueta="Victorias" valor={est.victorias} />
          <Dato etiqueta="Derrotas" valor={est.derrotas} />
          <Dato etiqueta="Horas" valor={est.horasJugadas} />
          <Dato etiqueta="Puntaje" valor={est.puntajeHabilidad} />
          <Dato etiqueta="Torneos ganados" valor={est.torneosGanados} />
        </div>
      </Tarjeta>

      <EvolucionJugador jugadorId={id} />

      <Tarjeta>
        <h2 className="mb-4 text-lg font-bold text-white">Logros</h2>
        {(jugador.logros || []).length === 0 ? (
          <p className="text-sm text-slate-500">Sin logros todavía.</p>
        ) : (
          <ul className="grid gap-3 sm:grid-cols-2">
            {jugador.logros.map((l) => {
              const def = nombreLogro(l.logroId)
              return (
                <li key={l.logroId} className="rounded-lg border border-ink-700 bg-ink-900 p-3">
                  <p className="font-semibold text-gold">{def?.nombre || l.logroId}</p>
                  {def?.descripcion && <p className="text-sm text-slate-400">{def.descripcion}</p>}
                  <p className="mt-1 text-xs text-slate-500">
                    {def?.puntos != null && `${def.puntos} pts · `}
                    {l.fechaObtencion && new Date(l.fechaObtencion).toLocaleDateString()}
                  </p>
                </li>
              )
            })}
          </ul>
        )}
      </Tarjeta>

      <div className="grid gap-4 md:grid-cols-2">
        <ListaJugadores titulo="Siguiendo" jugadores={siguiendo} />
        <ListaJugadores titulo="Seguidores" jugadores={seguidores} />
      </div>
    </div>
  )
}
