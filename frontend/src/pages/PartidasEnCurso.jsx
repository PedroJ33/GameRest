import { useCallback, useEffect, useMemo, useState } from 'react'
import api, { mensajeError } from '../lib/api'
import { useAuth } from '../lib/auth'
import { Aviso, Boton, Campo, Cargando, Etiqueta, Selector, Tarjeta, Titulo } from '../components/ui'

const REFRESCO_MS = 10000
const RESULTADOS_INDIVIDUALES = ['VICTORIA', 'DERROTA', 'EMPATE']

const tiempo = (s) => {
  const h = Math.floor(s / 3600)
  const m = Math.floor((s % 3600) / 60)
  const seg = s % 60
  const dos = (n) => String(n).padStart(2, '0')
  return h > 0 ? `${h}:${dos(m)}:${dos(seg)}` : `${dos(m)}:${dos(seg)}`
}

// Convierte el texto de un valor de marcador en número si lo es.
const valorMarcador = (t) => {
  const s = String(t).trim()
  return s !== '' && !Number.isNaN(Number(s)) ? Number(s) : s
}

// RF-37: partidas que se están jugando ahora (Redis), con marcador en vivo.
export default function PartidasEnCurso() {
  const { usuario } = useAuth() || {}
  const [partidas, setPartidas] = useState(null)
  const [jugadores, setJugadores] = useState([])
  const [juegos, setJuegos] = useState([])
  const [temporadas, setTemporadas] = useState([])
  const [filtro, setFiltro] = useState('')
  const [nueva, setNueva] = useState(false)
  const [error, setError] = useState('')
  const [ok, setOk] = useState('')

  const cargar = useCallback(
    () =>
      api
        .get('/partidas/en-curso', { params: filtro ? { videojuegoId: filtro } : {} })
        .then((r) => setPartidas(r.data))
        .catch((e) => { setPartidas((p) => p || []); setError(mensajeError(e)) }),
    [filtro],
  )

  useEffect(() => {
    Promise.all([api.get('/jugadores'), api.get('/videojuegos'), api.get('/temporadas')])
      .then(([j, v, t]) => { setJugadores(j.data); setJuegos(v.data); setTemporadas(t.data) })
      .catch((e) => setError(mensajeError(e)))
  }, [])

  // Carga inicial y refresco automático; el intervalo se limpia al desmontar o cambiar el filtro.
  useEffect(() => {
    cargar()
    const id = setInterval(cargar, REFRESCO_MS)
    return () => clearInterval(id)
  }, [cargar])

  const alias = useMemo(() => Object.fromEntries(jugadores.map((j) => [j.id, j.alias])), [jugadores])
  const juegoPorId = useMemo(() => Object.fromEntries(juegos.map((v) => [v.id, v])), [juegos])

  const avisar = (mensaje) => { setError(''); setOk(mensaje) }

  return (
    <div>
      <Titulo
        accion={
          <div className="flex gap-2">
            <Boton variante="secundario" onClick={() => { setError(''); setOk(''); cargar() }}>Actualizar</Boton>
            {!nueva && <Boton onClick={() => { setError(''); setOk(''); setNueva(true) }}>Iniciar partida</Boton>}
          </div>
        }
      >
        Partidas en curso
      </Titulo>
      <div className="space-y-4">
        <Aviso>{error}</Aviso>
        <Aviso tipo="ok">{ok}</Aviso>
        {nueva && (
          <FormIniciar
            jugadores={jugadores}
            juegos={juegos}
            temporadas={temporadas}
            usuarioId={usuario?.id}
            onError={(m) => { setOk(''); setError(m) }}
            onCancelar={() => setNueva(false)}
            onCreada={() => { setNueva(false); avisar('Partida iniciada.'); cargar() }}
          />
        )}
        <div className="w-full sm:w-64">
          <Selector etiqueta="Filtrar por videojuego" value={filtro} onChange={(e) => setFiltro(e.target.value)}>
            <option value="">Todos</option>
            {juegos.map((v) => <option key={v.id} value={v.id}>{v.titulo}</option>)}
          </Selector>
        </div>
        <p className="text-xs text-slate-500">Se actualiza automáticamente cada 10 segundos.</p>
        {!partidas ? (
          <Cargando />
        ) : partidas.length === 0 ? (
          <p className="py-10 text-center text-slate-500">No hay partidas en curso.</p>
        ) : (
          <ul className="space-y-4" aria-live="polite">
            {partidas.map((p) => (
              <li key={p.id}>
                <PartidaCard
                  partida={p}
                  juego={juegoPorId[p.videojuegoId]}
                  alias={alias}
                  onError={(m) => { setOk(''); setError(m) }}
                  onOk={avisar}
                  onCambio={cargar}
                />
              </li>
            ))}
          </ul>
        )}
      </div>
    </div>
  )
}

function FormIniciar({ jugadores, juegos, temporadas, usuarioId, onError, onCancelar, onCreada }) {
  const [form, setForm] = useState({ videojuegoId: '', modo: '', temporadaId: '', mapa: '' })
  const [elegidos, setElegidos] = useState(() => (usuarioId ? [usuarioId] : []))
  const [enviando, setEnviando] = useState(false)

  const juego = juegos.find((v) => v.id === form.videojuegoId)
  const mapas = juego?.atributosEspecificos?.mapas || []
  const activas = temporadas.filter((t) => t.estado === 'ACTIVA')

  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value })
  const cambiarJuego = (e) => setForm({ ...form, videojuegoId: e.target.value, modo: '', mapa: '' })
  const alternar = (id) => setElegidos((l) => (l.includes(id) ? l.filter((x) => x !== id) : [...l, id]))

  const enviar = async (e) => {
    e.preventDefault()
    if (elegidos.length < 2) return onError('Elige al menos dos jugadores.')
    setEnviando(true)
    try {
      await api.post('/partidas/en-curso', {
        videojuegoId: form.videojuegoId,
        modo: form.modo,
        temporadaId: form.temporadaId || null,
        mapa: form.mapa || null,
        participantes: elegidos.map((jugadorId) => ({ jugadorId })),
      })
      onCreada()
    } catch (err) {
      onError(mensajeError(err))
    } finally {
      setEnviando(false)
    }
  }

  return (
    <Tarjeta>
      <form onSubmit={enviar} className="space-y-4">
        <h2 className="text-lg font-bold text-white">Iniciar partida</h2>
        <div className="grid gap-3 sm:grid-cols-2">
          <Selector etiqueta="Videojuego" required value={form.videojuegoId} onChange={cambiarJuego}>
            <option value="">Selecciona…</option>
            {juegos.map((v) => <option key={v.id} value={v.id}>{v.titulo}</option>)}
          </Selector>
          <Selector etiqueta="Modo" required value={form.modo} onChange={set('modo')} disabled={!juego}>
            <option value="">Selecciona…</option>
            {(juego?.modos || []).map((m) => <option key={m} value={m}>{m}</option>)}
          </Selector>
          <Selector etiqueta="Temporada (opcional)" value={form.temporadaId} onChange={set('temporadaId')}>
            <option value="">Sin temporada</option>
            {activas.map((t) => <option key={t.id} value={t.id}>{t.nombre}</option>)}
          </Selector>
          <div>
            <Campo etiqueta="Mapa (opcional)" value={form.mapa} onChange={set('mapa')} list="mapas-nueva" />
            <datalist id="mapas-nueva">{mapas.map((m) => <option key={m} value={m} />)}</datalist>
          </div>
        </div>
        <fieldset>
          <legend className="mb-1 text-sm text-slate-400">Jugadores (mínimo 2) · {elegidos.length} elegidos</legend>
          <div className="grid max-h-56 gap-1 overflow-y-auto rounded-lg border border-ink-700 bg-ink-900 p-2 sm:grid-cols-2 lg:grid-cols-3">
            {jugadores.map((j) => (
              <label key={j.id} className="flex items-center gap-2 rounded px-2 py-1 text-sm text-slate-200 hover:bg-ink-700/50">
                <input type="checkbox" checked={elegidos.includes(j.id)} onChange={() => alternar(j.id)} />
                {j.alias}
              </label>
            ))}
          </div>
        </fieldset>
        <div className="flex gap-2">
          <Boton type="submit" disabled={enviando}>Iniciar</Boton>
          <Boton type="button" variante="secundario" onClick={onCancelar}>Cancelar</Boton>
        </div>
      </form>
    </Tarjeta>
  )
}

function PartidaCard({ partida: p, juego, alias, onError, onOk, onCambio }) {
  const [panel, setPanel] = useState(null) // 'marcador' | 'finalizar'
  const marcador = Object.entries(p.marcador || {})

  const descartar = async () => {
    if (!window.confirm('¿Descartar esta partida? No se guardará ningún resultado.')) return
    try {
      await api.delete(`/partidas/en-curso/${p.id}`)
      onOk('Partida descartada.')
      onCambio()
    } catch (err) {
      onError(mensajeError(err))
    }
  }

  const abrir = (nombre) => setPanel(panel === nombre ? null : nombre)

  return (
    <Tarjeta>
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 className="text-lg font-bold text-white">{juego?.titulo || p.videojuegoId}</h2>
          <p className="text-sm text-slate-400">
            {p.modo}{p.mapa ? ` · ${p.mapa}` : ''} · Tiempo: <span className="font-mono text-slate-200">{tiempo(p.tiempoTranscurridoSegundos)}</span>
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <Etiqueta>En curso</Etiqueta>
          <Boton variante="secundario" aria-expanded={panel === 'marcador'} onClick={() => abrir('marcador')}>Marcador</Boton>
          <Boton aria-expanded={panel === 'finalizar'} onClick={() => abrir('finalizar')}>Finalizar</Boton>
          <Boton variante="peligro" onClick={descartar}>Descartar</Boton>
        </div>
      </div>
      <p className="mt-3 text-sm text-slate-300">
        <span className="text-slate-400">Participantes: </span>
        {p.participantes.map((x) => alias[x.jugadorId] || x.jugadorId).join(' vs ')}
      </p>
      <p className="mt-1 text-sm text-slate-300">
        <span className="text-slate-400">Marcador: </span>
        {marcador.length === 0 ? '—' : marcador.map(([k, v]) => `${k}: ${v}`).join(' · ')}
      </p>
      {panel === 'marcador' && (
        <EditarMarcador
          partida={p}
          onError={onError}
          onGuardado={() => { setPanel(null); onOk('Marcador actualizado.'); onCambio() }}
        />
      )}
      {panel === 'finalizar' && (
        <FormFinalizar
          partida={p}
          juego={juego}
          alias={alias}
          onError={onError}
          onFinalizada={() => { setPanel(null); onOk('Partida finalizada y guardada.'); onCambio() }}
        />
      )}
    </Tarjeta>
  )
}

function EditarMarcador({ partida, onError, onGuardado }) {
  const inicial = Object.entries(partida.marcador || {}).map(([clave, valor]) => ({ clave, valor: String(valor) }))
  const [filas, setFilas] = useState(inicial.length ? inicial : [{ clave: '', valor: '' }])

  const cambiar = (i, campo) => (e) => setFilas(filas.map((f, j) => (j === i ? { ...f, [campo]: e.target.value } : f)))

  const guardar = async (e) => {
    e.preventDefault()
    const marcador = {}
    filas.forEach((f) => { if (f.clave.trim() && f.valor !== '') marcador[f.clave.trim()] = valorMarcador(f.valor) })
    if (Object.keys(marcador).length === 0) return onError('Agrega al menos una clave con valor.')
    try {
      await api.put(`/partidas/en-curso/${partida.id}/marcador`, { marcador })
      onGuardado()
    } catch (err) {
      onError(mensajeError(err))
    }
  }

  return (
    <form onSubmit={guardar} className="mt-4 space-y-3 border-t border-ink-700 pt-4">
      <h3 className="font-semibold text-white">Editar marcador</h3>
      {filas.map((f, i) => (
        <div key={i} className="grid grid-cols-[1fr_1fr_auto] items-end gap-2">
          <Campo etiqueta="Clave" value={f.clave} onChange={cambiar(i, 'clave')} placeholder="rondas_a" />
          <Campo etiqueta="Valor" value={f.valor} onChange={cambiar(i, 'valor')} placeholder="7" />
          <Boton type="button" variante="secundario" aria-label={`Quitar fila ${i + 1}`} onClick={() => setFilas(filas.filter((_, j) => j !== i))} disabled={filas.length === 1}>
            Quitar
          </Boton>
        </div>
      ))}
      <p className="text-xs text-slate-500">Las claves enviadas reemplazan a las existentes; las demás se conservan.</p>
      <div className="flex gap-2">
        <Boton type="button" variante="secundario" onClick={() => setFilas([...filas, { clave: '', valor: '' }])}>Agregar fila</Boton>
        <Boton type="submit">Guardar marcador</Boton>
      </div>
    </form>
  )
}

function FormFinalizar({ partida, juego, alias, onError, onFinalizada }) {
  const metricasDef = juego?.metricasPartida || []
  const [resultado, setResultado] = useState('VICTORIA')
  const [mapa, setMapa] = useState(partida.mapa || '')
  const [duracion, setDuracion] = useState('')
  const [filas, setFilas] = useState(() =>
    partida.participantes.map((x, i) => ({ jugadorId: x.jugadorId, resultadoIndividual: i === 0 ? 'VICTORIA' : 'DERROTA', metricas: {} })),
  )
  const [enviando, setEnviando] = useState(false)

  const cambiarFila = (i, parche) => setFilas(filas.map((f, j) => (j === i ? { ...f, ...parche } : f)))
  const cambiarMetrica = (i, nombre, valor) => cambiarFila(i, { metricas: { ...filas[i].metricas, [nombre]: valor } })

  const enviar = async (e) => {
    e.preventDefault()
    const body = {
      resultado,
      mapa: mapa || null,
      duracionMinutos: duracion ? Number(duracion) : null,
      participantes: filas.map((f) => {
        const metricas = {}
        metricasDef.forEach((m) => {
          const v = f.metricas[m.nombre]
          if (v === undefined || v === '') return
          metricas[m.nombre] = m.tipo === 'NUMERO' || m.tipo === 'PORCENTAJE' ? Number(v) : v
        })
        return { jugadorId: f.jugadorId, resultadoIndividual: f.resultadoIndividual, metricas }
      }),
    }
    setEnviando(true)
    try {
      await api.post(`/partidas/en-curso/${partida.id}/finalizar`, body)
      onFinalizada()
    } catch (err) {
      onError(mensajeError(err))
    } finally {
      setEnviando(false)
    }
  }

  const inputMetrica = (m, i) => {
    const comunes = {
      etiqueta: `${m.nombre}${m.obligatoria ? ' *' : ''}`,
      required: !!m.obligatoria,
      value: filas[i].metricas[m.nombre] ?? '',
      onChange: (e) => cambiarMetrica(i, m.nombre, e.target.value),
    }
    if (m.tipo === 'NUMERO') return <Campo {...comunes} type="number" step="any" />
    if (m.tipo === 'PORCENTAJE') return <Campo {...comunes} type="number" min="0" max="100" step="any" />
    if (m.tipo === 'TIEMPO') return <Campo {...comunes} placeholder="HH:mm:ss" pattern="\d{1,2}:[0-5]\d:[0-5]\d" title="Formato HH:mm:ss" />
    return <Campo {...comunes} />
  }

  return (
    <form onSubmit={enviar} className="mt-4 space-y-4 border-t border-ink-700 pt-4">
      <h3 className="font-semibold text-white">Finalizar partida</h3>
      <div className="grid gap-3 sm:grid-cols-3">
        <Selector etiqueta="Resultado" value={resultado} onChange={(e) => setResultado(e.target.value)}>
          <option value="VICTORIA">Victoria</option>
          <option value="EMPATE">Empate</option>
        </Selector>
        <Campo etiqueta="Mapa" value={mapa} onChange={(e) => setMapa(e.target.value)} />
        <Campo etiqueta="Duración en minutos (opcional)" type="number" min="1" value={duracion} onChange={(e) => setDuracion(e.target.value)} />
      </div>
      {filas.map((f, i) => (
        <fieldset key={f.jugadorId} className="rounded-lg border border-ink-700 p-3">
          <legend className="px-1 text-sm font-semibold text-white">{alias[f.jugadorId] || f.jugadorId}</legend>
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
            <Selector etiqueta="Resultado individual" value={f.resultadoIndividual} onChange={(e) => cambiarFila(i, { resultadoIndividual: e.target.value })}>
              {RESULTADOS_INDIVIDUALES.map((r) => <option key={r} value={r}>{r.charAt(0) + r.slice(1).toLowerCase()}</option>)}
            </Selector>
            {metricasDef.map((m) => <div key={m.nombre}>{inputMetrica(m, i)}</div>)}
          </div>
        </fieldset>
      ))}
      <Boton type="submit" disabled={enviando}>Finalizar y guardar</Boton>
    </form>
  )
}
