import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { api, mensajeError } from '../lib/api'
import { useAuth } from '../lib/auth'
import { Aviso, Boton, Campo, Tarjeta, Titulo } from '../components/ui'

export default function EquipoForm() {
  const { usuario } = useAuth()
  const navigate = useNavigate()
  const [f, setF] = useState({ nombre: '', tag: '', pais: '' })
  const [error, setError] = useState('')
  const [enviando, setEnviando] = useState(false)
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value })

  async function enviar(ev) {
    ev.preventDefault()
    setError('')
    setEnviando(true)
    try {
      const { data } = await api.post('/equipos', { ...f, capitanId: usuario.id })
      navigate(`/equipos/${data.id}`)
    } catch (e) {
      setError(mensajeError(e))
      setEnviando(false)
    }
  }

  return (
    <div className="max-w-lg">
      <Titulo>Nuevo equipo</Titulo>
      <Tarjeta>
        <form onSubmit={enviar} className="space-y-4">
          <Campo etiqueta="Nombre" required value={f.nombre} onChange={set('nombre')} />
          <Campo etiqueta="Tag" required value={f.tag} onChange={set('tag')} />
          <Campo etiqueta="País" required value={f.pais} onChange={set('pais')} />
          <p className="text-xs text-slate-500">Serás el capitán del equipo.</p>
          <Aviso>{error}</Aviso>
          <Boton type="submit" disabled={enviando}>Crear equipo</Boton>
        </form>
      </Tarjeta>
    </div>
  )
}
