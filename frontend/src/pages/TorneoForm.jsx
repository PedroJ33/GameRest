import { useEffect, useState } from 'react'
import { useNavigate, Link } from 'react-router-dom'
import { api, mensajeError } from '../lib/api'
import { Titulo, Tarjeta, Boton, Campo, Selector, Aviso } from '../components/ui'

export default function TorneoForm() {
  const nav = useNavigate()
  const [videojuegos, setVideojuegos] = useState([])
  const [temporadas, setTemporadas] = useState([])
  const [error, setError] = useState('')
  const [enviando, setEnviando] = useState(false)
  const [f, setF] = useState({
    nombre: '',
    videojuegoId: '',
    temporadaId: '',
    fechaInicio: '',
    fechaFin: '',
    formato: 'LIGA',
    tipo: 'INDIVIDUAL',
  })

  useEffect(() => {
    Promise.all([api.get('/videojuegos'), api.get('/temporadas')])
      .then(([v, t]) => {
        setVideojuegos(v.data)
        setTemporadas(t.data)
      })
      .catch((e) => setError(mensajeError(e)))
  }, [])

  const cambiar = (campo) => (e) => setF({ ...f, [campo]: e.target.value })

  async function enviar(e) {
    e.preventDefault()
    setEnviando(true)
    setError('')
    try {
      const { data } = await api.post('/torneos', f)
      nav(`/torneos/${data.id}`)
    } catch (err) {
      setError(mensajeError(err))
      setEnviando(false)
    }
  }

  return (
    <div className="max-w-xl">
      <Titulo>Nuevo torneo</Titulo>
      <Tarjeta>
        <form onSubmit={enviar} className="space-y-4">
          <Campo etiqueta="Nombre" required value={f.nombre} onChange={cambiar('nombre')} />
          <Selector etiqueta="Videojuego" required value={f.videojuegoId} onChange={cambiar('videojuegoId')}>
            <option value="">Selecciona…</option>
            {videojuegos.map((v) => (
              <option key={v.id} value={v.id}>{v.titulo}</option>
            ))}
          </Selector>
          <Selector etiqueta="Temporada" required value={f.temporadaId} onChange={cambiar('temporadaId')}>
            <option value="">Selecciona…</option>
            {temporadas.map((t) => (
              <option key={t.id} value={t.id}>{t.nombre}</option>
            ))}
          </Selector>
          <div className="grid grid-cols-2 gap-4">
            <Campo etiqueta="Fecha inicio" type="date" required value={f.fechaInicio} onChange={cambiar('fechaInicio')} />
            <Campo etiqueta="Fecha fin" type="date" required value={f.fechaFin} onChange={cambiar('fechaFin')} />
          </div>
          <div className="grid grid-cols-2 gap-4">
            <Selector etiqueta="Formato" value={f.formato} onChange={cambiar('formato')}>
              <option value="LIGA">Liga</option>
              <option value="ELIMINACION_DIRECTA">Eliminación directa</option>
            </Selector>
            <Selector etiqueta="Tipo" value={f.tipo} onChange={cambiar('tipo')}>
              <option value="INDIVIDUAL">Individual</option>
              <option value="EQUIPOS">Equipos</option>
            </Selector>
          </div>
          <Aviso>{error}</Aviso>
          <div className="flex gap-3">
            <Boton type="submit" disabled={enviando}>Crear</Boton>
            <Link to="/torneos"><Boton type="button" variante="secundario">Cancelar</Boton></Link>
          </div>
        </form>
      </Tarjeta>
    </div>
  )
}
