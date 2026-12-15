import { useCallback, useEffect, useState } from 'react'
import { useNavigate, useParams, Link } from 'react-router-dom'
import { api, mensajeError } from '../lib/api'
import { Titulo, Subtitulo, Tarjeta, Bloque, Boton, Campo, Selector, Aviso, Etiqueta, Cargando } from '../components/ui'

export default function TorneoDetalle() {
  const { id } = useParams()
  const nav = useNavigate()
  const [t, setT] = useState(null)
  const [nombres, setNombres] = useState({})
  const [candidatos, setCandidatos] = useState([])
  const [clasif, setClasif] = useState([])
  const [error, setError] = useState('')
  const [ok, setOk] = useState('')

  // Inscripción
  const [participante, setParticipante] = useState('')
  // Nueva fase
  const [faseNombre, setFaseNombre] = useState('')
  const [pares, setPares] = useState([{ a: '', b: '' }])
  // Ganador del torneo
  const [campeon, setCampeon] = useState('')
  // Entradas por enfrentamiento (clave "orden-numero")
  const [ganadores, setGanadores] = useState({})
  const [partidas, setPartidas] = useState({})

  const cargar = useCallback(async () => {
    try {
      const { data } = await api.get(`/torneos/${id}`)
      setT(data)
      const ruta = data.tipo === 'EQUIPOS' ? '/equipos' : '/jugadores'
      const lista = (await api.get(ruta)).data
      setCandidatos(lista)
      setNombres(Object.fromEntries(lista.map((x) => [x.id, x.alias || x.nombre])))
      if (data.estado !== 'INSCRIPCIONES') {
        setClasif((await api.get(`/torneos/${id}/clasificacion`)).data)
      } else setClasif([])
    } catch (e) {
      setError(mensajeError(e))
    }
  }, [id])

  useEffect(() => {
    cargar()
  }, [cargar])

  // Ejecuta una acción que devuelve el torneo actualizado
  async function accion(fn, mensaje) {
    setError('')
    setOk('')
    try {
      await fn()
      if (mensaje) setOk(mensaje)
      await cargar()
    } catch (e) {
      setError(mensajeError(e))
    }
  }

  if (!t) return error ? <Aviso>{error}</Aviso> : <Cargando />

  const nom = (pid) => (pid ? nombres[pid] || pid : '—')
  const base = `/torneos/${id}`
  const insc = t.estado === 'INSCRIPCIONES'
  const enCurso = t.estado === 'EN_CURSO'
  const disponibles = candidatos.filter((c) => !t.inscritos.includes(c.id))
  const inscritosOpciones = t.inscritos.map((p) => (
    <option key={p} value={p}>{nom(p)}</option>
  ))

  return (
    <div className="space-y-6">
      <Titulo accion={<Link to="/torneos" className="text-sm text-ink underline-offset-4 hover:underline">← Torneos</Link>}>
        {t.nombre}
      </Titulo>
      <Aviso>{error}</Aviso>
      <Aviso tipo="ok">{ok}</Aviso>

      <Tarjeta>
        <div className="mb-3 flex flex-wrap items-center gap-3">
          <Etiqueta>{t.estado}</Etiqueta>
          <span className="text-sm text-mid-gray">{t.formato} · {t.tipo}</span>
          <span className="text-sm text-mid-gray">{t.fechaInicio} → {t.fechaFin}</span>
        </div>
        {t.ganadorId && <p className="mb-3 font-semibold text-ink">Campeón: {nom(t.ganadorId)}</p>}
        <div className="flex flex-wrap items-end gap-3">
          {insc && (
            <Boton onClick={() => accion(() => api.post(`${base}/iniciar`), 'Torneo iniciado')}>Iniciar</Boton>
          )}
          {enCurso && (
            <>
              <div className="w-56">
                <Selector etiqueta="Campeón" value={campeon} onChange={(e) => setCampeon(e.target.value)}>
                  <option value="">Automático (según resultados)</option>
                  {inscritosOpciones}
                </Selector>
              </div>
              <Boton
                onClick={() => accion(() => api.post(`${base}/finalizar`, campeon ? { ganadorId: campeon } : {}), 'Torneo finalizado')}
              >
                Finalizar
              </Boton>
            </>
          )}
          {(insc || enCurso) && (
            <Boton
              variante="peligro"
              onClick={() => confirm('¿Cancelar el torneo?') && accion(() => api.post(`${base}/cancelar`), 'Torneo cancelado')}
            >
              Cancelar torneo
            </Boton>
          )}
          {insc && (
            <Boton
              variante="peligro"
              onClick={async () => {
                if (!confirm('¿Eliminar el torneo?')) return
                try {
                  await api.delete(base)
                  nav('/torneos')
                } catch (e) {
                  setError(mensajeError(e))
                }
              }}
            >
              Eliminar
            </Boton>
          )}
        </div>
      </Tarjeta>

      <Tarjeta>
        <Subtitulo className="mb-3">Inscritos ({t.inscritos.length})</Subtitulo>
        {t.inscritos.length === 0 && <p className="text-sm text-mid-gray">Sin inscritos.</p>}
        <ul className="mb-4 divide-y divide-hairline">
          {t.inscritos.map((p) => (
            <li key={p} className="flex items-center justify-between py-2.5 text-sm text-ink">
              {nom(p)}
              {insc && (
                <Boton variante="secundario" onClick={() => accion(() => api.delete(`${base}/inscritos/${p}`))}>
                  Retirar
                </Boton>
              )}
            </li>
          ))}
        </ul>
        {insc && (
          <div className="flex items-end gap-3">
            <div className="w-64">
              <Selector
                etiqueta={t.tipo === 'EQUIPOS' ? 'Inscribir equipo' : 'Inscribir jugador'}
                value={participante}
                onChange={(e) => setParticipante(e.target.value)}
              >
                <option value="">Selecciona…</option>
                {disponibles.map((c) => (
                  <option key={c.id} value={c.id}>{c.alias || c.nombre}</option>
                ))}
              </Selector>
            </div>
            <Boton
              disabled={!participante}
              onClick={() =>
                accion(async () => {
                  await api.post(`${base}/inscritos`, { participanteId: participante })
                  setParticipante('')
                })
              }
            >
              Inscribir
            </Boton>
          </div>
        )}
      </Tarjeta>

      <Tarjeta>
        <Subtitulo className="mb-3">Fases y enfrentamientos</Subtitulo>
        {(!t.fases || t.fases.length === 0) && <p className="text-sm text-mid-gray">Sin fases.</p>}
        {t.fases?.map((fase) => (
          <div key={fase.orden} className="mb-5">
            <h3 className="mb-2 font-semibold text-ink">{fase.orden}. {fase.nombre}</h3>
            <div className="space-y-2">
              {fase.enfrentamientos.map((en) => {
                const k = `${fase.orden}-${en.numero}`
                const ruta = `${base}/fases/${fase.orden}/enfrentamientos/${en.numero}`
                return (
                  <Bloque key={k} className="text-sm">
                    <p className="text-ink">
                      #{en.numero} {nom(en.participanteAId)} <span className="text-mid-gray">vs</span> {nom(en.participanteBId)}
                    </p>
                    {en.ganadorId ? (
                      <p className="mt-1 font-semibold text-ink">
                        Ganador: {nom(en.ganadorId)}
                        {en.partidaId && <span className="text-mid-gray"> (partida {en.partidaId})</span>}
                      </p>
                    ) : (
                      enCurso && (
                        <div className="mt-2 flex flex-wrap items-end gap-3">
                          <div className="w-48">
                            <Selector
                              etiqueta="Ganador"
                              value={ganadores[k] || ''}
                              onChange={(e) => setGanadores({ ...ganadores, [k]: e.target.value })}
                            >
                              <option value="">Selecciona…</option>
                              <option value={en.participanteAId}>{nom(en.participanteAId)}</option>
                              <option value={en.participanteBId}>{nom(en.participanteBId)}</option>
                            </Selector>
                          </div>
                          <Boton
                            disabled={!ganadores[k]}
                            onClick={() => accion(() => api.post(`${ruta}/ganador`, { ganadorId: ganadores[k] }))}
                          >
                            Asignar
                          </Boton>
                          <div className="w-56">
                            <Campo
                              etiqueta="Id de partida"
                              value={partidas[k] || ''}
                              onChange={(e) => setPartidas({ ...partidas, [k]: e.target.value })}
                            />
                          </div>
                          <Boton
                            variante="secundario"
                            disabled={!partidas[k]}
                            onClick={() => accion(() => api.post(`${ruta}/partida`, { partidaId: partidas[k].trim() }))}
                          >
                            Asociar partida
                          </Boton>
                        </div>
                      )
                    )}
                  </Bloque>
                )
              })}
            </div>
          </div>
        ))}

        {enCurso && (
          <form
            className="mt-4 space-y-3 border-t border-hairline pt-4"
            onSubmit={(e) => {
              e.preventDefault()
              accion(async () => {
                await api.post(`${base}/fases`, {
                  nombre: faseNombre,
                  enfrentamientos: pares.map((p) => ({ participanteAId: p.a, participanteBId: p.b })),
                })
                setFaseNombre('')
                setPares([{ a: '', b: '' }])
              }, 'Fase creada')
            }}
          >
            <h3 className="font-semibold text-ink">Nueva fase</h3>
            <Campo etiqueta="Nombre de la fase" required value={faseNombre} onChange={(e) => setFaseNombre(e.target.value)} />
            {pares.map((p, i) => (
              <div key={i} className="grid grid-cols-[1fr_1fr_auto] items-end gap-3">
                <Selector etiqueta={`Enfrentamiento ${i + 1} · A`} required value={p.a}
                  onChange={(e) => setPares(pares.map((x, j) => (j === i ? { ...x, a: e.target.value } : x)))}>
                  <option value="">Selecciona…</option>
                  {inscritosOpciones}
                </Selector>
                <Selector etiqueta="B" required value={p.b}
                  onChange={(e) => setPares(pares.map((x, j) => (j === i ? { ...x, b: e.target.value } : x)))}>
                  <option value="">Selecciona…</option>
                  {inscritosOpciones}
                </Selector>
                <Boton type="button" variante="secundario" disabled={pares.length === 1}
                  onClick={() => setPares(pares.filter((_, j) => j !== i))}>
                  Quitar
                </Boton>
              </div>
            ))}
            <div className="flex gap-3">
              <Boton type="button" variante="secundario" onClick={() => setPares([...pares, { a: '', b: '' }])}>
                + Enfrentamiento
              </Boton>
              <Boton type="submit">Crear fase</Boton>
            </div>
          </form>
        )}
      </Tarjeta>

      {!insc && (
        <Tarjeta>
          <Subtitulo className="mb-3">Clasificación</Subtitulo>
          {clasif.length === 0 ? (
            <p className="text-sm text-mid-gray">Sin datos todavía.</p>
          ) : (
            <table className="w-full text-left text-sm">
              <thead className="text-caption font-medium uppercase text-mid-gray">
                <tr>
                  <th className="py-2.5 font-medium">#</th><th>Participante</th><th>PJ</th><th>G</th><th>E</th><th>P</th><th>Dif</th><th>Pts</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-hairline text-ink">
                {clasif.map((c) => (
                  <tr key={c.participanteId} className="border-t border-hairline">
                    <td className="py-2.5">{c.posicion}</td>
                    <td>{nom(c.participanteId)}</td>
                    <td>{c.jugados}</td>
                    <td>{c.ganados}</td>
                    <td>{c.empatados}</td>
                    <td>{c.perdidos}</td>
                    <td>{c.diferencia}</td>
                    <td className="font-semibold tabular-nums">{c.puntos}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </Tarjeta>
      )}
    </div>
  )
}
