import { useEffect, useState } from 'react'
import api, { mensajeError } from '../lib/api'
import { Titulo, Tarjeta, Boton, Campo, Selector, Aviso, Etiqueta, Cargando } from '../components/ui'

const metricas = (m) => Object.entries(m || {}).map(([k, v]) => `${k}: ${v}`).join(' · ') || '—'
const pct = (v) => `${v}%`
const fecha = (f) => (f ? String(f).slice(0, 16).replace('T', ' ') : '—')

// Un reporte = ruta, filtros que admite y columnas [titulo, función(fila)].
// `filtros`: limite, videojuego, temporada, tipo, desde/hasta, criterio.
const REPORTES = {
  'top-victorias': {
    titulo: 'Top victorias (RF-41)',
    filtros: ['limite', 'videojuego', 'temporada'],
    columnas: [['#', (r) => r.posicion], ['Jugador', (r) => r.alias], ['País', (r) => r.pais], ['Partidas', (r) => r.partidas],
      ['V', (r) => r.victorias], ['E', (r) => r.empates], ['D', (r) => r.derrotas], ['% victorias', (r) => pct(r.porcentajeVictorias)]],
  },
  'juegos-populares': {
    titulo: 'Juegos populares (RF-42)',
    filtros: ['limite', 'temporada'],
    columnas: [['#', (r) => r.posicion], ['Videojuego', (r) => r.titulo], ['Género', (r) => r.genero], ['Partidas', (r) => r.partidas],
      ['Jugadores', (r) => r.jugadoresUnicos], ['Horas-jugador', (r) => r.horasJugadas]],
  },
  'rendimiento-temporada': {
    titulo: 'Rendimiento por temporada (RF-43)',
    filtros: ['tipo', 'videojuego', 'temporada'],
    columnas: [['Temporada', (r) => r.nombre], ['Tipo', (r) => r.tipo], ['Participantes', (r) => r.participantes], ['Partidas', (r) => r.partidas],
      ['Victorias', (r) => r.victorias], ['% victorias', (r) => pct(r.porcentajeVictorias)], ['Métricas promedio', (r) => metricas(r.metricasPromedio)]],
  },
  'mejores-equipos': {
    titulo: 'Mejores equipos (RF-44)',
    filtros: ['limite', 'videojuego', 'temporada'],
    columnas: [['#', (r) => r.posicion], ['Equipo', (r) => `${r.nombre} [${r.tag}]`], ['Partidas', (r) => r.partidas], ['V', (r) => r.victorias],
      ['D', (r) => r.derrotas], ['Torneos ganados', (r) => r.torneosGanados], ['Efectividad', (r) => pct(r.efectividad)]],
  },
  'estadisticas-genero': {
    titulo: 'Estadísticas por género (RF-45)',
    filtros: ['temporada'],
    columnas: [['Género', (r) => r.genero], ['Videojuegos', (r) => r.videojuegos], ['Partidas', (r) => r.partidas],
      ['Jugadores', (r) => r.jugadoresUnicos], ['Duración prom. (min)', (r) => r.duracionPromedioMinutos]],
  },
  partidas: {
    titulo: 'Partidas entre fechas (RF-46)',
    filtros: ['fechas', 'videojuego'],
    paginado: true,
    columnas: [['Fecha', (r) => fecha(r.fecha)], ['Modo', (r) => r.modo], ['Mapa', (r) => r.mapa || '—'], ['Duración', (r) => `${r.duracionMinutos} min`],
      ['Estado', (r) => r.estado], ['Resultado', (r) => r.resultado]],
  },
  'clasificador-jugadores': {
    titulo: 'Clasificador de jugadores (RF-49)',
    filtros: ['criterio'],
    columnas: [['Grupo', (r) => r.grupo], ['Jugadores', (r) => r.jugadores], ['Prom. partidas', (r) => r.promedioPartidas],
      ['Prom. victorias', (r) => r.promedioVictorias], ['% victorias', (r) => pct(r.porcentajeVictorias)], ['Prom. horas', (r) => r.promedioHorasJugadas],
      ['Prom. nivel', (r) => r.promedioNivel], ['Prom. habilidad', (r) => r.promedioPuntajeHabilidad]],
  },
}
const CRITERIOS = ['pais', 'plataforma', 'genero', 'nivel', 'habilidad']
const hoy = () => new Date().toISOString().slice(0, 10)
const hace30 = () => new Date(Date.now() - 30 * 864e5).toISOString().slice(0, 10)

export default function Reportes() {
  const [clave, setClave] = useState('top-victorias')
  const [f, setF] = useState({ limite: 10, videojuego: '', temporada: '', tipo: 'jugador', criterio: 'pais', desde: hace30(), hasta: hoy() })
  const [pagina, setPagina] = useState(0)
  const [datos, setDatos] = useState(null)
  const [cache, setCache] = useState('')
  const [juegos, setJuegos] = useState([])
  const [temporadas, setTemporadas] = useState([])
  const [error, setError] = useState('')
  const [aviso, setAviso] = useState('')

  useEffect(() => {
    Promise.all([api.get('/videojuegos'), api.get('/temporadas')])
      .then(([v, t]) => { setJuegos(v.data); setTemporadas(t.data) })
      .catch((e) => setError(mensajeError(e)))
  }, [])

  const rep = REPORTES[clave]
  const set = (k) => (e) => { setF({ ...f, [k]: e.target.value }); setPagina(0) }
  const usa = (n) => rep.filtros.includes(n)

  // Solo se envían los filtros que el reporte admite y que tienen valor.
  const params = () => {
    const p = {}
    if (usa('limite')) p.limite = f.limite
    if (usa('videojuego') && f.videojuego) p.videojuego = f.videojuego
    if (usa('temporada') && f.temporada) p.temporada = f.temporada
    if (usa('tipo')) p.tipo = f.tipo
    if (usa('criterio')) p.criterio = f.criterio
    if (usa('fechas')) { p.desde = f.desde; p.hasta = f.hasta; p.pagina = pagina; p.tamano = 20 }
    return p
  }

  const cargar = () => {
    setError('')
    setAviso('')
    setDatos(null)
    // Se guarda con su reporte: al cambiar de pestaña no se mezcla la forma de un reporte con otro
    api.get(`/reportes/${clave}`, { params: params() })
      .then((r) => { setDatos({ clave, valor: r.data }); setCache(r.headers['x-cache'] || '') })
      .catch((e) => { setDatos({ clave, valor: [] }); setCache(''); setError(mensajeError(e)) })
  }
  useEffect(cargar, [clave, f, pagina])

  const vaciarCache = async () => {
    setError('')
    try {
      const { data } = await api.delete('/reportes/cache')
      cargar()
      setAviso(`Caché vaciada (${data.reportesBorrados} reportes).`)
    } catch (e) {
      setError(mensajeError(e))
    }
  }

  const valor = datos?.clave === clave ? datos.valor : null
  const filas = rep.paginado ? valor?.contenido : valor

  return (
    <div>
      <Titulo accion={<Boton variante="secundario" onClick={vaciarCache}>Vaciar caché</Boton>}>Reportes</Titulo>
      <div className="space-y-4">
        <div className="flex w-fit max-w-full flex-wrap gap-1 rounded-control bg-canvas p-1">
          {Object.entries(REPORTES).map(([k, r]) => (
            <button key={k} aria-pressed={k === clave} onClick={() => { setClave(k); setPagina(0) }}
              className={`h-8 rounded-control px-3 text-sm font-medium transition-colors duration-150 ${k === clave ? 'bg-paper text-ink shadow-card' : 'text-mid-gray hover:text-ink'}`}>
              {r.titulo}
            </button>
          ))}
        </div>
        <Tarjeta className="grid gap-3 sm:grid-cols-4">
          {usa('limite') && (
            <Selector etiqueta="Mostrar" value={f.limite} onChange={set('limite')}>
              {[10, 25, 50].map((n) => <option key={n} value={n}>Top {n}</option>)}
            </Selector>
          )}
          {usa('tipo') && (
            <Selector etiqueta="Tipo" value={f.tipo} onChange={set('tipo')}>
              <option value="jugador">Jugador</option>
              <option value="equipo">Equipo</option>
            </Selector>
          )}
          {usa('criterio') && (
            <Selector etiqueta="Agrupar por" value={f.criterio} onChange={set('criterio')}>
              {CRITERIOS.map((c) => <option key={c} value={c}>{c}</option>)}
            </Selector>
          )}
          {usa('videojuego') && (
            <Selector etiqueta="Videojuego" value={f.videojuego} onChange={set('videojuego')}>
              <option value="">Todos</option>
              {juegos.map((v) => <option key={v.id} value={v.id}>{v.titulo}</option>)}
            </Selector>
          )}
          {usa('temporada') && (
            <Selector etiqueta="Temporada" value={f.temporada} onChange={set('temporada')}>
              <option value="">Todas</option>
              {temporadas.map((t) => <option key={t.id} value={t.id}>{t.nombre}</option>)}
            </Selector>
          )}
          {usa('fechas') && (
            <>
              <Campo etiqueta="Desde" type="date" value={f.desde} max={f.hasta} onChange={set('desde')} />
              <Campo etiqueta="Hasta" type="date" value={f.hasta} min={f.desde} onChange={set('hasta')} />
            </>
          )}
        </Tarjeta>
        <div className="flex items-center gap-3">
          {cache && <Etiqueta>{cache === 'HIT' ? 'Desde caché (Redis)' : 'Calculado en MongoDB'}</Etiqueta>}
        </div>
        <Aviso>{error}</Aviso>
        <Aviso tipo="ok">{aviso}</Aviso>
        {!filas ? (
          !error && <Cargando />
        ) : filas.length === 0 ? (
          <p className="py-10 text-center text-mid-gray">Sin datos para estos filtros.</p>
        ) : (
          <Tarjeta className="overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead className="text-caption font-medium uppercase text-mid-gray">
                <tr>{rep.columnas.map(([t]) => <th key={t} className="px-2 py-2.5">{t}</th>)}</tr>
              </thead>
              <tbody className="divide-y divide-hairline">
                {filas.map((r, i) => (
                  <tr key={i}>{rep.columnas.map(([t, fn]) => <td key={t} className="px-2 py-2.5 text-ink">{fn(r)}</td>)}</tr>
                ))}
              </tbody>
            </table>
          </Tarjeta>
        )}
        {rep.paginado && valor?.totalPaginas > 1 && (
          <div className="flex items-center justify-center gap-3 text-sm text-mid-gray">
            <Boton variante="secundario" disabled={pagina === 0} onClick={() => setPagina(pagina - 1)}>Anterior</Boton>
            <span>Página {valor.pagina + 1} de {valor.totalPaginas} · {valor.totalElementos} partidas</span>
            <Boton variante="secundario" disabled={pagina + 1 >= valor.totalPaginas} onClick={() => setPagina(pagina + 1)}>Siguiente</Boton>
          </div>
        )}
      </div>
    </div>
  )
}
