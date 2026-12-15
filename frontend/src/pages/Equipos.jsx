import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api, mensajeError } from '../lib/api'
import { Aviso, Campo, Cargando, Etiqueta, Tarjeta, Titulo, claseBoton } from '../components/ui'

export default function Equipos() {
  const [equipos, setEquipos] = useState(null)
  const [pais, setPais] = useState('')
  const [error, setError] = useState('')

  useEffect(() => {
    const p = pais.trim()
    const t = setTimeout(() => {
      setError('')
      api
        .get(p ? `/equipos/pais/${encodeURIComponent(p)}` : '/equipos')
        .then((r) => setEquipos(r.data))
        .catch((e) => setError(mensajeError(e)))
    }, 300)
    return () => clearTimeout(t)
  }, [pais])

  return (
    <div>
      <Titulo
        accion={
          <Link to="/equipos/nuevo" className={claseBoton('primario')}>
            Nuevo equipo
          </Link>
        }
      >
        Equipos
      </Titulo>
      <div className="mb-6 max-w-xs">
        <Campo etiqueta="Filtrar por país" value={pais} onChange={(e) => setPais(e.target.value)} placeholder="Ej. México" />
      </div>
      <Aviso>{error}</Aviso>
      {!equipos && !error ? (
        <Cargando />
      ) : equipos && equipos.length === 0 ? (
        <p className="py-10 text-center text-sm text-mid-gray">No hay equipos.</p>
      ) : (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {(equipos || []).map((e) => (
            <Link key={e.id} to={`/equipos/${e.id}`}>
              <Tarjeta className="h-full transition-colors hover:border-ink">
                <div className="flex items-center justify-between">
                  <h2 className="text-lg font-semibold tracking-[-0.01em] text-ink">{e.nombre}</h2>
                  <Etiqueta>{e.tag}</Etiqueta>
                </div>
                <p className="mt-1 text-sm text-mid-gray">{e.pais}</p>
                <p className="mt-3 text-sm font-medium text-ink-soft">
                  {(e.miembros || []).filter((m) => !m.fechaSalida).length} miembros activos
                </p>
              </Tarjeta>
            </Link>
          ))}
        </div>
      )}
    </div>
  )
}
