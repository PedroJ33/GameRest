import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import api, { mensajeError } from '../lib/api'
import { useAuth } from '../lib/auth'
import { Titulo, Tarjeta, Boton, Selector, Aviso, Etiqueta, Cargando } from '../components/ui'

const REFRESCO_MS = 5000

const mmss = (seg) => {
  const s = Math.max(0, Math.floor(Number(seg) || 0))
  return `${String(Math.floor(s / 60)).padStart(2, '0')}:${String(s % 60).padStart(2, '0')}`
}

export default function Emparejamiento() {
  const { usuario } = useAuth()
  const [juegos, setJuegos] = useState(null)
  const [juegoId, setJuegoId] = useState('')
  const [modo, setModo] = useState('')
  const [estado, setEstado] = useState(null)
  const [espera, setEspera] = useState(null)
  const [error, setError] = useState('')
  const [info, setInfo] = useState('')
  const [ocupado, setOcupado] = useState(false)

  const juego = juegos?.find((j) => j.id === juegoId)
  const modos = juego?.modos || []
  const enCola = estado?.estado === 'EN_COLA'
  const emparejado = estado?.estado === 'EMPAREJADO'
  const nombreJuego = (id) => juegos?.find((j) => j.id === id)?.titulo || id

  useEffect(() => {
    api.get('/videojuegos')
      .then((r) => {
        const activos = r.data.filter((j) => j.activo !== false && j.modos?.length)
        setJuegos(activos)
        if (activos[0]) { setJuegoId(activos[0].id); setModo(activos[0].modos[0]) }
      })
      .catch((e) => { setJuegos([]); setError(mensajeError(e)) })
  }, [])

  const cargarEstado = useCallback(
    () => api.get('/emparejamiento/estado').then((r) => setEstado(r.data)).catch((e) => setError(mensajeError(e))),
    [],
  )
  const cargarEspera = useCallback(() => {
    if (!juegoId || !modo) return Promise.resolve()
    return api.get('/emparejamiento/cola', { params: { videojuegoId: juegoId, modo } })
      .then((r) => setEspera(r.data))
      .catch((e) => setError(mensajeError(e)))
  }, [juegoId, modo])

  // Refresco automático cada ~5 s; se limpia al desmontar o cambiar de cola.
  useEffect(() => {
    if (!usuario) return undefined
    cargarEstado()
    const id = setInterval(cargarEstado, REFRESCO_MS)
    return () => clearInterval(id)
  }, [usuario, cargarEstado])

  useEffect(() => {
    setEspera(null)
    cargarEspera()
    const id = setInterval(cargarEspera, REFRESCO_MS)
    return () => clearInterval(id)
  }, [cargarEspera])

  const cambiarJuego = (e) => {
    const j = juegos.find((x) => x.id === e.target.value)
    setJuegoId(j.id)
    setModo(j.modos[0])
  }

  const ejecutar = async (accion) => {
    setError('')
    setInfo('')
    setOcupado(true)
    try {
      await accion()
    } catch (err) {
      setError(mensajeError(err))
    } finally {
      setOcupado(false)
    }
  }

  const entrar = () => ejecutar(async () => {
    const { data } = await api.post('/emparejamiento/cola', { videojuegoId: juegoId, modo })
    setEstado(data)
    setInfo(data.estado === 'EMPAREJADO' ? 'Se formó tu partida.' : 'Entraste a la cola.')
    await cargarEspera()
  })

  const salir = () => ejecutar(async () => {
    await api.delete('/emparejamiento/cola')
    setInfo('Saliste de la cola.')
    await Promise.all([cargarEstado(), cargarEspera()])
  })

  const emparejar = () => ejecutar(async () => {
    const { data } = await api.post('/emparejamiento/emparejar', { videojuegoId: juegoId, modo })
    setInfo(
      data.partidasCreadas === 0
        ? `No se formó ninguna partida. Siguen esperando ${data.jugadoresEnEspera}.`
        : `Se formaron ${data.partidasCreadas} partida(s). Siguen esperando ${data.jugadoresEnEspera}.`,
    )
    await Promise.all([cargarEstado(), cargarEspera()])
  })

  if (!usuario) {
    return (
      <div>
        <Titulo>Emparejamiento</Titulo>
        <Aviso>Inicia sesión para usar la cola de emparejamiento.</Aviso>
      </div>
    )
  }

  const p = estado?.partida

  return (
    <div>
      <Titulo>Emparejamiento</Titulo>
      <div className="space-y-4">
        <Aviso>{error}</Aviso>
        <Aviso tipo="ok">{info}</Aviso>

        <Tarjeta>
          <h2 className="mb-2 text-lg font-bold text-white">Mi estado</h2>
          <div aria-live="polite">
            {!estado ? (
              <Cargando />
            ) : enCola ? (
              <p className="text-slate-300">
                <Etiqueta>EN COLA</Etiqueta>{' '}
                {nombreJuego(estado.videojuegoId)} · {estado.modo}
                {estado.posicion != null && <> · posición {estado.posicion}</>}
                {estado.esperaSegundos != null && <> · esperando {mmss(estado.esperaSegundos)}</>}
                {estado.jugadoresEnCola != null && <> · {estado.jugadoresEnCola} en la cola</>}
              </p>
            ) : emparejado ? (
              <div className="space-y-1 text-slate-300">
                <p>
                  <Etiqueta>EMPAREJADO</Etiqueta>{' '}
                  {p ? `${nombreJuego(p.videojuegoId)} · ${p.modo}${p.mapa ? ` · ${p.mapa}` : ''}` : 'Ya tienes una partida en curso.'}
                </p>
                {p && (
                  <p className="text-sm text-slate-400">
                    {p.participantes?.length ?? 0} participantes · transcurrido {mmss(p.tiempoTranscurridoSegundos)}
                  </p>
                )}
                <Link to="/en-curso" className="text-sm font-semibold text-accent-hover underline">Ver partidas en curso</Link>
              </div>
            ) : (
              <p className="text-slate-300"><Etiqueta>LIBRE</Etiqueta> No estás en ninguna cola.</p>
            )}
          </div>
        </Tarjeta>

        <Tarjeta>
          <h2 className="mb-3 text-lg font-bold text-white">Cola</h2>
          {!juegos ? (
            <Cargando />
          ) : juegos.length === 0 ? (
            <p className="text-slate-500">No hay videojuegos con modos disponibles.</p>
          ) : (
            <div className="grid gap-3 sm:grid-cols-2">
              <Selector etiqueta="Videojuego" value={juegoId} onChange={cambiarJuego}>
                {juegos.map((j) => <option key={j.id} value={j.id}>{j.titulo}</option>)}
              </Selector>
              <Selector etiqueta="Modo" value={modo} onChange={(e) => setModo(e.target.value)}>
                {modos.map((m) => <option key={m} value={m}>{m}</option>)}
              </Selector>
              <div className="flex flex-wrap gap-2 sm:col-span-2">
                <Boton onClick={entrar} disabled={ocupado || enCola || emparejado || !modo}>Entrar a la cola</Boton>
                <Boton variante="secundario" onClick={salir} disabled={ocupado || !enCola}>Salir de la cola</Boton>
                <Boton variante="secundario" onClick={emparejar} disabled={ocupado || !modo || !espera || espera.length < 2}>
                  Emparejar ahora
                </Boton>
              </div>
            </div>
          )}
        </Tarjeta>

        {juegos?.length > 0 && (
          <Tarjeta className="overflow-x-auto">
            <h2 className="mb-2 text-lg font-bold text-white">En espera</h2>
            {!espera ? (
              <Cargando />
            ) : espera.length === 0 ? (
              <p className="py-6 text-center text-slate-500">Nadie espera en esta cola.</p>
            ) : (
              <table className="w-full text-left text-sm">
                <caption className="sr-only">Jugadores esperando en {juego?.titulo} · {modo}</caption>
                <thead className="text-slate-400">
                  <tr><th className="p-2">Alias</th><th className="p-2">Puntaje de habilidad</th><th className="p-2">Espera</th></tr>
                </thead>
                <tbody className="divide-y divide-ink-700">
                  {espera.map((e) => (
                    <tr key={e.jugadorId}>
                      <td className="p-2 font-semibold text-white">{e.alias}{e.jugadorId === usuario.id && ' (tú)'}</td>
                      <td className="p-2 text-gold">{Number(e.puntajeHabilidad).toFixed(1)}</td>
                      <td className="p-2 text-slate-300">{mmss(e.esperaSegundos)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </Tarjeta>
        )}
      </div>
    </div>
  )
}
