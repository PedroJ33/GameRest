import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api, mensajeError } from '../lib/api'
import { Titulo, Tarjeta, Boton, Selector, Aviso, Etiqueta, Cargando } from '../components/ui'

export default function Torneos() {
  const [torneos, setTorneos] = useState(null)
  const [estado, setEstado] = useState('')
  const [error, setError] = useState('')

  useEffect(() => {
    let activo = true
    api
      .get('/torneos', { params: estado ? { estado } : {} })
      .then((r) => activo && (setTorneos(r.data), setError('')))
      .catch((e) => activo && setError(mensajeError(e)))
    return () => {
      activo = false
    }
  }, [estado])

  return (
    <div>
      <Titulo
        accion={
          <Link to="/torneos/nuevo">
            <Boton>Nuevo torneo</Boton>
          </Link>
        }
      >
        Torneos
      </Titulo>
      <div className="mb-6 max-w-xs">
        <Selector etiqueta="Estado" value={estado} onChange={(e) => { setTorneos(null); setEstado(e.target.value) }}>
          <option value="">Todos</option>
          <option value="INSCRIPCIONES">Inscripciones</option>
          <option value="EN_CURSO">En curso</option>
          <option value="FINALIZADO">Finalizado</option>
          <option value="CANCELADO">Cancelado</option>
        </Selector>
      </div>
      <Aviso>{error}</Aviso>
      {!torneos && !error && <Cargando />}
      {torneos && torneos.length === 0 && <p className="text-mid-gray">No hay torneos.</p>}
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {torneos?.map((t) => (
          <Link key={t.id} to={`/torneos/${t.id}`}>
            <Tarjeta className="h-full transition hover:border-ink">
              <div className="mb-2 flex items-start justify-between gap-2">
                <h2 className="text-lg font-semibold text-ink">{t.nombre}</h2>
                <Etiqueta>{t.estado}</Etiqueta>
              </div>
              <p className="text-sm text-mid-gray">
                {t.formato} · {t.tipo}
              </p>
              <p className="text-sm text-mid-gray">
                {t.fechaInicio} → {t.fechaFin}
              </p>
              <p className="mt-2 text-sm font-semibold text-ink">{t.inscritos?.length ?? 0} inscritos</p>
            </Tarjeta>
          </Link>
        ))}
      </div>
    </div>
  )
}
