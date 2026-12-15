import { useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { api, mensajeError } from '../lib/api'
import { Titulo, Tarjeta, Boton, Campo, Aviso, Cargando } from '../components/ui'

const TIPOS = ['NUMERO', 'TEXTO', 'TIEMPO', 'PORCENTAJE']
const lista = (t) => t.split(',').map((s) => s.trim()).filter(Boolean)
const vacio = { titulo: '', genero: '', plataformas: '', desarrolladora: '', fechaLanzamiento: '', modos: '', steamAppId: '', atributos: '', metricas: '' }

export default function VideojuegoForm() {
  const { id } = useParams()
  const navigate = useNavigate()
  const [f, setF] = useState(vacio)
  const [cargando, setCargando] = useState(Boolean(id))
  const [guardando, setGuardando] = useState(false)
  const [error, setError] = useState('')
  const [steamId, setSteamId] = useState('')

  useEffect(() => {
    if (!id) return
    api.get(`/videojuegos/${id}`).then(({ data: j }) => {
      setF({
        titulo: j.titulo || '',
        genero: j.genero || '',
        plataformas: (j.plataformas || []).join(', '),
        desarrolladora: j.desarrolladora || '',
        fechaLanzamiento: j.fechaLanzamiento || '',
        modos: (j.modos || []).join(', '),
        steamAppId: j.steamAppId ?? '',
        atributos: Object.entries(j.atributosEspecificos || {}).map(([k, v]) => `${k}=${typeof v === 'object' ? JSON.stringify(v) : v}`).join('\n'),
        metricas: (j.metricasPartida || []).map((m) => `${m.nombre}, ${m.tipo || 'NUMERO'}, ${m.obligatoria ? 'si' : 'no'}`).join('\n'),
      })
    }).catch((e) => setError(mensajeError(e))).finally(() => setCargando(false))
  }, [id])

  const cambiar = (k) => (e) => setF({ ...f, [k]: e.target.value })

  const guardar = async (e) => {
    e.preventDefault()
    setError('')
    const atributosEspecificos = {}
    f.atributos.split('\n').map((l) => l.trim()).filter(Boolean).forEach((l) => {
      const i = l.indexOf('=')
      if (i > 0) atributosEspecificos[l.slice(0, i).trim()] = l.slice(i + 1).trim()
    })
    const metricasPartida = f.metricas.split('\n').map((l) => l.trim()).filter(Boolean).map((l) => {
      const [nombre, tipo, obl] = l.split(',').map((s) => s.trim())
      return { nombre, tipo: TIPOS.includes((tipo || '').toUpperCase()) ? tipo.toUpperCase() : 'NUMERO', obligatoria: /^(si|sí|true|1)$/i.test(obl || '') }
    })
    const cuerpo = {
      titulo: f.titulo,
      genero: f.genero,
      plataformas: lista(f.plataformas),
      desarrolladora: f.desarrolladora || null,
      fechaLanzamiento: f.fechaLanzamiento || null,
      modos: lista(f.modos),
      atributosEspecificos,
      metricasPartida,
      steamAppId: f.steamAppId ? Number(f.steamAppId) : null,
    }
    setGuardando(true)
    try {
      const { data } = id ? await api.put(`/videojuegos/${id}`, cuerpo) : await api.post('/videojuegos', cuerpo)
      navigate(`/videojuegos/${data.id}`)
    } catch (err) {
      setError(mensajeError(err))
      setGuardando(false)
    }
  }

  const importar = async () => {
    if (!steamId) return
    setError('')
    setGuardando(true)
    try {
      const { data } = await api.post(`/videojuegos/steam/${steamId}/importar`)
      navigate(`/videojuegos/${data.id}`)
    } catch (err) {
      setError(mensajeError(err))
      setGuardando(false)
    }
  }

  if (cargando) return <Cargando />

  return (
    <div className="max-w-2xl">
      <Titulo>{id ? 'Editar videojuego' : 'Nuevo videojuego'}</Titulo>
      {!id && (
        <Tarjeta className="mb-5">
          <p className="mb-2 text-sm text-slate-400">Importar desde Steam por App ID</p>
          <div className="flex items-end gap-3">
            <div className="flex-1"><Campo etiqueta="Steam App ID" type="number" value={steamId} onChange={(e) => setSteamId(e.target.value)} /></div>
            <Boton type="button" variante="secundario" onClick={importar} disabled={guardando || !steamId}>Importar</Boton>
          </div>
        </Tarjeta>
      )}
      <form onSubmit={guardar} className="space-y-4">
        <Campo etiqueta="Título" required value={f.titulo} onChange={cambiar('titulo')} />
        <Campo etiqueta="Género" required value={f.genero} onChange={cambiar('genero')} />
        <Campo etiqueta="Plataformas (separadas por coma)" required value={f.plataformas} onChange={cambiar('plataformas')} />
        <Campo etiqueta="Modos de juego (separados por coma)" required value={f.modos} onChange={cambiar('modos')} />
        <Campo etiqueta="Desarrolladora" value={f.desarrolladora} onChange={cambiar('desarrolladora')} />
        <Campo etiqueta="Fecha de lanzamiento" type="date" value={f.fechaLanzamiento} onChange={cambiar('fechaLanzamiento')} />
        <Campo etiqueta="Steam App ID" type="number" value={f.steamAppId} onChange={cambiar('steamAppId')} />
        <label className="block text-sm">
          <span className="mb-1 block text-slate-400">Atributos específicos (clave=valor por línea)</span>
          <textarea rows={3} value={f.atributos} onChange={cambiar('atributos')} className="w-full rounded-lg border border-ink-700 bg-ink-900 px-3 py-2 text-white outline-none focus:border-accent" />
        </label>
        <label className="block text-sm">
          <span className="mb-1 block text-slate-400">Métricas de partida (nombre, TIPO, si/no obligatoria; una por línea. Tipos: {TIPOS.join(', ')})</span>
          <textarea rows={3} value={f.metricas} onChange={cambiar('metricas')} className="w-full rounded-lg border border-ink-700 bg-ink-900 px-3 py-2 text-white outline-none focus:border-accent" />
        </label>
        <Aviso>{error}</Aviso>
        <div className="flex gap-3">
          <Boton type="submit" disabled={guardando}>{guardando ? 'Guardando…' : 'Guardar'}</Boton>
          <Boton type="button" variante="secundario" onClick={() => navigate(-1)}>Cancelar</Boton>
        </div>
      </form>
    </div>
  )
}
