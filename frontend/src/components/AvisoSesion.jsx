import { useEffect, useState } from 'react'
import api from '../lib/api'
import { useAuth } from '../lib/auth'

// Aviso de sesión por expirar (RF-38). Se monta en Layout.
// Consulta GET /jugadores/sesion al montar y cada 60 s; entre consultas descuenta
// localmente. Solo muestra la barra cuando faltan 300 s o menos.
const UMBRAL_AVISO = 300
const INTERVALO_CONSULTA = 60_000

const formato = (segundos) => {
  const m = Math.floor(segundos / 60)
  const s = String(segundos % 60).padStart(2, '0')
  return `${m}:${s}`
}

export default function AvisoSesion() {
  const { logout } = useAuth()
  // estado: segundos devueltos por el servidor y el instante (ms) de esa consulta.
  const [estado, setEstado] = useState(null)
  // ahora: reloj que avanza solo mientras haya un temporizador pendiente.
  const [ahora, setAhora] = useState(() => Date.now())

  // Consulta inicial y refresco cada 60 s; se limpia al desmontar.
  useEffect(() => {
    let vivo = true
    const consultar = () =>
      api
        .get('/jugadores/sesion')
        .then(({ data }) => {
          if (!vivo) return
          const instante = Date.now()
          setEstado({ segundos: data.expiraEnSegundos, desde: instante })
          setAhora(instante)
        })
        .catch(() => {
          // Un 401 ya lo gestiona el interceptor de api.js; aquí simplemente no mostramos nada.
          if (vivo) setEstado(null)
        })
    consultar()
    const id = setInterval(consultar, INTERVALO_CONSULTA)
    return () => {
      vivo = false
      clearInterval(id)
    }
  }, [])

  const restantes = estado
    ? Math.max(0, estado.segundos - Math.floor((ahora - estado.desde) / 1000))
    : null

  // Temporizador: con más de 5 min solo despierta justo al cruzar el umbral;
  // por debajo del umbral descuenta cada segundo.
  useEffect(() => {
    if (restantes === null) return
    const espera = restantes > UMBRAL_AVISO ? (restantes - UMBRAL_AVISO) * 1000 : 1000
    const id = setTimeout(() => setAhora(Date.now()), espera)
    return () => clearTimeout(id)
  }, [restantes, ahora])

  if (restantes === null || restantes > UMBRAL_AVISO) return null

  const cerrar = async () => {
    await logout()
    window.location.assign('/login')
  }

  return (
    <div
      role="status"
      className="flex flex-wrap items-center justify-center gap-x-4 gap-y-2 border-b border-hairline bg-paper px-6 py-2 text-center text-sm text-ink"
    >
      <span><span aria-hidden="true" className="mr-2 inline-block size-1.5 -translate-y-px rounded-full bg-ember" />Tu sesión expira en <strong className="font-semibold tabular-nums">{formato(restantes)}</strong>. Guarda tu trabajo.</span>
      <button
        type="button"
        onClick={cerrar}
        className="h-8 rounded-control bg-ink px-3 font-medium text-paper transition-colors duration-150 hover:bg-ink-soft/85"
      >
        Cerrar sesión
      </button>
    </div>
  )
}
