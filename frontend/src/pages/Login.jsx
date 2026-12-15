import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import api, { mensajeError } from '../lib/api'
import { useAuth } from '../lib/auth'
import { Tarjeta, Boton, Campo, Aviso } from '../components/ui'
import { Marca } from '../components/Layout'

const csv = (t) => t.split(',').map((s) => s.trim()).filter(Boolean)

export default function Login() {
  const { login } = useAuth()
  const navigate = useNavigate()
  const [modo, setModo] = useState('login')
  const [f, setF] = useState({ alias: '', correo: '', password: '', pais: '', plataformas: '', generos: '' })
  const [error, setError] = useState('')
  const [ok, setOk] = useState('')
  const [enviando, setEnviando] = useState(false)
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value })

  const enviar = async (e) => {
    e.preventDefault()
    setError('')
    setOk('')
    setEnviando(true)
    try {
      if (modo === 'registro') {
        await api.post('/jugadores/registro', {
          alias: f.alias,
          correo: f.correo,
          password: f.password,
          pais: f.pais || null,
          plataformas: csv(f.plataformas),
          generosFavoritos: csv(f.generos),
        })
        setOk('Cuenta creada. Ahora inicia sesión.')
        setModo('login')
      } else {
        await login({ correo: f.correo, password: f.password })
        navigate('/')
      }
    } catch (err) {
      setError(mensajeError(err))
    } finally {
      setEnviando(false)
    }
  }

  const tab = (m, txt) => (
    <button
      type="button"
      onClick={() => { setModo(m); setError(''); setOk('') }}
      aria-pressed={modo === m}
      className={`h-8 flex-1 rounded-control text-sm font-medium transition-colors duration-150 ${modo === m ? 'bg-paper text-ink shadow-card' : 'text-mid-gray hover:text-ink'}`}
    >
      {txt}
    </button>
  )

  return (
    <div className="flex min-h-screen items-center justify-center p-4">
      <div className="w-full max-w-sm space-y-8">
        <div className="space-y-3 text-center">
          <Marca />
          <h1 className="text-display font-semibold text-balance text-ink">
            {modo === 'login' ? 'Bienvenido de vuelta' : 'Crea tu cuenta'}
          </h1>
          <p className="text-pretty text-mid-gray">Torneos, partidas y rankings de videojuegos en un solo lugar.</p>
        </div>
        <Tarjeta>
          <div className="mb-5 flex gap-1 rounded-control bg-canvas p-1">{tab('login', 'Iniciar sesión')}{tab('registro', 'Registro')}</div>
          <form onSubmit={enviar} className="space-y-4">
            {modo === 'registro' && <Campo etiqueta="Alias" required value={f.alias} onChange={set('alias')} />}
            <Campo etiqueta="Correo" type="email" required value={f.correo} onChange={set('correo')} />
            <Campo etiqueta="Contraseña" type="password" required value={f.password} onChange={set('password')} />
            {modo === 'registro' && (
              <>
                <Campo etiqueta="País" value={f.pais} onChange={set('pais')} />
                <Campo etiqueta="Plataformas (separadas por coma)" value={f.plataformas} onChange={set('plataformas')} />
                <Campo etiqueta="Géneros favoritos (separados por coma)" value={f.generos} onChange={set('generos')} />
              </>
            )}
            <Aviso>{error}</Aviso>
            <Aviso tipo="ok">{ok}</Aviso>
            <Boton type="submit" disabled={enviando} className="w-full">
              {modo === 'login' ? 'Entrar' : 'Crear cuenta'}
            </Boton>
          </form>
        </Tarjeta>
      </div>
    </div>
  )
}
