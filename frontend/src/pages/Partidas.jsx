import { useEffect, useState } from 'react'
import api, { mensajeError } from '../lib/api'
import { Aviso, Boton, Campo, Cargando, Selector, Tarjeta, Titulo } from '../components/ui'

const participanteVacio = () => ({ jugadorId: '', equipoId: '', personaje: '', resultadoIndividual: '', metricas: {} })

function Historial({ jugadores, equipos, videojuegos, refresco }) {
  const [alcance, setAlcance] = useState('jugador')
  const [entidad, setEntidad] = useState('')
  const [juego, setJuego] = useState('')
  const [pagina, setPagina] = useState(0)
  const [datos, setDatos] = useState(null)
  const [error, setError] = useState('')

  const nombreJuego = (id) => videojuegos.find((v) => v.id === id)?.titulo || id
  const nombreJugador = (id) => jugadores.find((j) => j.id === id)?.alias || id

  useEffect(() => {
    let ruta
    if (alcance === 'videojuego') {
      if (!juego) return setDatos(null)
      ruta = `/partidas/videojuego/${juego}/historial`
    } else {
      if (!entidad) return setDatos(null)
      ruta = `/partidas/${alcance}/${entidad}` + (juego ? `/videojuego/${juego}` : '') + '/historial'
    }
    setError('')
    api
      .get(ruta, { params: { pagina, tamano: 10 } })
      .then((r) => setDatos(r.data))
      .catch((e) => {
        setError(mensajeError(e))
        setDatos(null)
      })
  }, [alcance, entidad, juego, pagina, refresco])

  const cambiar = (fn) => (e) => {
    fn(e.target.value)
    setPagina(0)
  }

  return (
    <Tarjeta>
      <h2 className="mb-4 text-lg font-bold text-white">Historial</h2>
      <div className="mb-4 grid gap-3 md:grid-cols-3">
        <Selector etiqueta="Ver por" value={alcance} onChange={(e) => { setAlcance(e.target.value); setEntidad(''); setPagina(0) }}>
          <option value="jugador">Jugador</option>
          <option value="equipo">Equipo</option>
          <option value="videojuego">Videojuego</option>
        </Selector>
        {alcance !== 'videojuego' && (
          <Selector etiqueta={alcance === 'jugador' ? 'Jugador' : 'Equipo'} value={entidad} onChange={cambiar(setEntidad)}>
            <option value="">Selecciona…</option>
            {(alcance === 'jugador' ? jugadores : equipos).map((x) => (
              <option key={x.id} value={x.id}>{x.alias || x.nombre}</option>
            ))}
          </Selector>
        )}
        <Selector etiqueta="Videojuego" value={juego} onChange={cambiar(setJuego)}>
          <option value="">{alcance === 'videojuego' ? 'Selecciona…' : '(todos)'}</option>
          {videojuegos.map((v) => <option key={v.id} value={v.id}>{v.titulo}</option>)}
        </Selector>
      </div>
      <Aviso>{error}</Aviso>
      {!datos ? (
        <p className="py-6 text-center text-slate-500">Selecciona un filtro para ver partidas.</p>
      ) : datos.content.length === 0 ? (
        <p className="py-6 text-center text-slate-500">Sin partidas.</p>
      ) : (
        <>
          <ul className="space-y-3">
            {datos.content.map((p) => (
              <li key={p.id} className="rounded-lg border border-ink-700 bg-ink-900 p-3 text-sm">
                <p className="font-semibold text-white">
                  {nombreJuego(p.videojuegoId)} · {p.modo}{p.mapa ? ` · ${p.mapa}` : ''}
                </p>
                <p className="text-slate-400">
                  {p.fecha && new Date(p.fecha).toLocaleString()} · {p.duracionMinutos} min · {p.estado}
                  {p.resultado ? ` · ${p.resultado}` : ''}
                </p>
                <ul className="mt-2 space-y-0.5 text-slate-300">
                  {(p.participantes || []).map((x, i) => (
                    <li key={i}>
                      <span className="text-gold">{nombreJugador(x.jugadorId)}</span>
                      {x.resultadoIndividual ? ` (${x.resultadoIndividual})` : ''}
                      {x.metricas && Object.keys(x.metricas).length > 0 &&
                        ' — ' + Object.entries(x.metricas).map(([k, v]) => `${k}: ${v}`).join(', ')}
                    </li>
                  ))}
                </ul>
              </li>
            ))}
          </ul>
          <div className="mt-4 flex items-center justify-center gap-3 text-sm text-slate-400">
            <Boton variante="secundario" disabled={pagina === 0} onClick={() => setPagina(pagina - 1)}>Anterior</Boton>
            <span>Página {pagina + 1} de {Math.max(datos.totalPages, 1)}</span>
            <Boton variante="secundario" disabled={pagina + 1 >= datos.totalPages} onClick={() => setPagina(pagina + 1)}>Siguiente</Boton>
          </div>
        </>
      )}
    </Tarjeta>
  )
}

function Registro({ jugadores, equipos, videojuegos, alCrear }) {
  const [form, setForm] = useState({
    videojuegoId: '', fecha: '', duracionMinutos: '', modo: '', mapa: '', resultado: '',
    estado: 'FINALIZADA', temporadaId: '', torneoId: '',
  })
  const [participantes, setParticipantes] = useState([participanteVacio()])
  const [error, setError] = useState('')
  const [ok, setOk] = useState('')

  const juego = videojuegos.find((v) => v.id === form.videojuegoId)
  const metricasDef = juego?.metricasPartida || []
  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value })
  const setPart = (i, k, v) => setParticipantes(participantes.map((p, n) => (n === i ? { ...p, [k]: v } : p)))
  const setMetrica = (i, nombre, v) =>
    setParticipantes(participantes.map((p, n) => (n === i ? { ...p, metricas: { ...p.metricas, [nombre]: v } } : p)))

  const enviar = async (ev) => {
    ev.preventDefault()
    setError('')
    setOk('')
    const cuerpo = {
      videojuegoId: form.videojuegoId,
      fecha: form.fecha.length === 16 ? `${form.fecha}:00` : form.fecha,
      duracionMinutos: Number(form.duracionMinutos),
      modo: form.modo,
      estado: form.estado,
      participantes: participantes.map((p) => {
        const metricas = {}
        metricasDef.forEach((m) => {
          const v = p.metricas[m.nombre]
          if (v === undefined || v === '') return
          metricas[m.nombre] = m.tipo === 'NUMERO' || m.tipo === 'PORCENTAJE' ? Number(v) : v
        })
        const x = { jugadorId: p.jugadorId, metricas }
        if (p.equipoId) x.equipoId = p.equipoId
        if (p.personaje) x.personaje = p.personaje
        if (p.resultadoIndividual) x.resultadoIndividual = p.resultadoIndividual
        return x
      }),
    }
    ;['mapa', 'resultado', 'temporadaId', 'torneoId'].forEach((k) => form[k] && (cuerpo[k] = form[k]))
    try {
      await api.post('/partidas', cuerpo)
      setOk('Partida registrada')
      setParticipantes([participanteVacio()])
      alCrear()
    } catch (e) {
      setError(mensajeError(e))
    }
  }

  const ayuda = { NUMERO: 'número', TEXTO: 'texto', TIEMPO: 'HH:mm:ss', PORCENTAJE: '0-100' }

  return (
    <Tarjeta>
      <h2 className="mb-4 text-lg font-bold text-white">Registrar partida</h2>
      <form onSubmit={enviar} className="space-y-4">
        <div className="grid gap-4 md:grid-cols-3">
          <Selector etiqueta="Videojuego" required value={form.videojuegoId} onChange={(e) => { setForm({ ...form, videojuegoId: e.target.value, modo: '' }); setParticipantes(participantes.map((p) => ({ ...p, metricas: {} }))) }}>
            <option value="">Selecciona…</option>
            {videojuegos.map((v) => <option key={v.id} value={v.id}>{v.titulo}</option>)}
          </Selector>
          {juego?.modos?.length ? (
            <Selector etiqueta="Modo" required value={form.modo} onChange={set('modo')}>
              <option value="">Selecciona…</option>
              {juego.modos.map((m) => <option key={m} value={m}>{m}</option>)}
            </Selector>
          ) : (
            <Campo etiqueta="Modo" required value={form.modo} onChange={set('modo')} />
          )}
          <Selector etiqueta="Estado" value={form.estado} onChange={set('estado')}>
            <option value="EN_CURSO">EN_CURSO</option>
            <option value="FINALIZADA">FINALIZADA</option>
            <option value="CANCELADA">CANCELADA</option>
          </Selector>
          <Campo etiqueta="Fecha y hora" type="datetime-local" required value={form.fecha} onChange={set('fecha')} />
          <Campo etiqueta="Duración (min)" type="number" min="1" required value={form.duracionMinutos} onChange={set('duracionMinutos')} />
          <Campo etiqueta="Mapa" value={form.mapa} onChange={set('mapa')} />
          <Campo etiqueta="Resultado" value={form.resultado} onChange={set('resultado')} />
          <Campo etiqueta="ID temporada (opcional)" value={form.temporadaId} onChange={set('temporadaId')} />
          <Campo etiqueta="ID torneo (opcional)" value={form.torneoId} onChange={set('torneoId')} />
        </div>

        <h3 className="font-bold text-white">Participantes</h3>
        {!juego && <p className="text-sm text-slate-500">Elige un videojuego para ver sus métricas.</p>}
        {participantes.map((p, i) => (
          <div key={i} className="rounded-lg border border-ink-700 bg-ink-900 p-3">
            <div className="grid gap-3 md:grid-cols-4">
              <Selector etiqueta="Jugador" required value={p.jugadorId} onChange={(e) => setPart(i, 'jugadorId', e.target.value)}>
                <option value="">Selecciona…</option>
                {jugadores.map((j) => <option key={j.id} value={j.id}>{j.alias}</option>)}
              </Selector>
              <Selector etiqueta="Equipo" value={p.equipoId} onChange={(e) => setPart(i, 'equipoId', e.target.value)}>
                <option value="">(ninguno)</option>
                {equipos.map((q) => <option key={q.id} value={q.id}>{q.nombre}</option>)}
              </Selector>
              <Campo etiqueta="Personaje" value={p.personaje} onChange={(e) => setPart(i, 'personaje', e.target.value)} />
              <Campo etiqueta="Resultado individual" value={p.resultadoIndividual} onChange={(e) => setPart(i, 'resultadoIndividual', e.target.value)} />
            </div>
            {metricasDef.length > 0 && (
              <div className="mt-3 grid gap-3 md:grid-cols-4">
                {metricasDef.map((m) => (
                  <Campo
                    key={m.nombre}
                    etiqueta={`${m.nombre} (${ayuda[m.tipo] || m.tipo})${m.obligatoria ? ' *' : ''}`}
                    required={!!m.obligatoria}
                    type={m.tipo === 'NUMERO' || m.tipo === 'PORCENTAJE' ? 'number' : 'text'}
                    step="any"
                    placeholder={m.tipo === 'TIEMPO' ? '00:12:30' : ''}
                    value={p.metricas[m.nombre] ?? ''}
                    onChange={(e) => setMetrica(i, m.nombre, e.target.value)}
                  />
                ))}
              </div>
            )}
            {participantes.length > 1 && (
              <Boton type="button" variante="peligro" className="mt-3" onClick={() => setParticipantes(participantes.filter((_, n) => n !== i))}>
                Quitar
              </Boton>
            )}
          </div>
        ))}
        <div className="flex gap-2">
          <Boton type="button" variante="secundario" onClick={() => setParticipantes([...participantes, participanteVacio()])}>
            Añadir participante
          </Boton>
          <Boton type="submit">Registrar</Boton>
        </div>
        <Aviso>{error}</Aviso>
        <Aviso tipo="ok">{ok}</Aviso>
      </form>
    </Tarjeta>
  )
}

export default function Partidas() {
  const [base, setBase] = useState(null)
  const [error, setError] = useState('')
  const [refresco, setRefresco] = useState(0)

  useEffect(() => {
    Promise.all([api.get('/jugadores'), api.get('/equipos'), api.get('/videojuegos')])
      .then(([j, e, v]) => setBase({ jugadores: j.data, equipos: e.data, videojuegos: v.data }))
      .catch((e) => setError(mensajeError(e)))
  }, [])

  if (!base) return error ? <Aviso>{error}</Aviso> : <Cargando />

  return (
    <div className="space-y-6">
      <Titulo>Partidas</Titulo>
      <Registro {...base} alCrear={() => setRefresco(refresco + 1)} />
      <Historial {...base} refresco={refresco} />
    </div>
  )
}
