import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import api, { mensajeError } from '../lib/api'
import { Aviso, Boton, Campo, Cargando, Etiqueta, Selector, Tarjeta, Titulo } from '../components/ui'

export default function Jugadores() {
  const [jugadores, setJugadores] = useState(null)
  const [error, setError] = useState('')
  const [alias, setAlias] = useState('')
  const [filtro, setFiltro] = useState('')
  const [valor, setValor] = useState('')

  const cargar = async (ruta, params) => {
    setError('')
    setJugadores(null)
    try {
      const { data } = await api.get(ruta, { params })
      setJugadores(data)
    } catch (e) {
      setError(mensajeError(e))
      setJugadores([])
    }
  }

  useEffect(() => {
    cargar('/jugadores')
  }, [])

  const buscar = (ev) => {
    ev.preventDefault()
    setFiltro('')
    setValor('')
    if (alias.trim()) cargar('/jugadores/buscar', { alias: alias.trim() })
    else cargar('/jugadores')
  }

  const filtrar = (ev) => {
    ev.preventDefault()
    setAlias('')
    if (filtro && valor.trim()) cargar(`/jugadores/${filtro}/${encodeURIComponent(valor.trim())}`)
    else cargar('/jugadores')
  }

  return (
    <div>
      <Titulo>Jugadores</Titulo>
      <Tarjeta className="mb-6 grid gap-4 md:grid-cols-2">
        <form onSubmit={buscar} className="flex items-end gap-2">
          <div className="flex-1">
            <Campo etiqueta="Buscar por alias" value={alias} onChange={(e) => setAlias(e.target.value)} />
          </div>
          <Boton type="submit">Buscar</Boton>
        </form>
        <form onSubmit={filtrar} className="flex items-end gap-2">
          <div className="w-40">
            <Selector etiqueta="Filtrar por" value={filtro} onChange={(e) => setFiltro(e.target.value)}>
              <option value="">(todos)</option>
              <option value="pais">País</option>
              <option value="plataforma">Plataforma</option>
              <option value="genero">Género</option>
              <option value="nivel">Nivel</option>
            </Selector>
          </div>
          <div className="flex-1">
            <Campo
              etiqueta="Valor"
              type={filtro === 'nivel' ? 'number' : 'text'}
              value={valor}
              onChange={(e) => setValor(e.target.value)}
            />
          </div>
          <Boton type="submit" variante="secundario">Aplicar</Boton>
        </form>
      </Tarjeta>

      <Aviso>{error}</Aviso>
      {jugadores === null ? (
        <Cargando />
      ) : jugadores.length === 0 ? (
        <p className="py-10 text-center text-sm text-mid-gray">No hay jugadores.</p>
      ) : (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {jugadores.map((j) => (
            <Link key={j.id} to={`/jugadores/${j.id}`}>
              <Tarjeta className="h-full transition-colors hover:border-ink">
                <h2 className="text-lg font-semibold tracking-[-0.01em] text-ink">{j.alias}</h2>
                <p className="text-sm text-mid-gray">{j.pais || 'Sin país'}</p>
                <p className="mt-2 text-sm font-medium text-ink-soft">
                  Nivel {j.estadisticas?.nivel ?? 1} · {j.estadisticas?.partidasJugadas ?? 0} partidas
                </p>
                <div className="mt-3 flex flex-wrap gap-1">
                  {(j.plataformas || []).map((p) => (
                    <Etiqueta key={p}>{p}</Etiqueta>
                  ))}
                </div>
              </Tarjeta>
            </Link>
          ))}
        </div>
      )}
    </div>
  )
}
