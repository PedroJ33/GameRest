import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import api, { mensajeError } from '../lib/api'
import { useAuth } from '../lib/auth'
import { Tarjeta, Boton, Campo, Aviso } from '../components/ui'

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
      className={`flex-1 rounded-lg py-2 text-sm font-semibold ${modo === m ? 'bg-accent text-white' : 'bg-ink-700 text-slate-300'}`}
    >
      {txt}
    </button>
  )

  return (
    <div className="flex min-h-screen items-center justify-center bg-ink-900 p-4">
      <div className="w-full max-w-md space-y-6">
        <h1 className="text-center text-5xl font-extrabold tracking-tight text-gold">GAMEREST</h1>
        <Tarjeta>
          <div className="mb-4 flex gap-2">{tab('login', 'Iniciar sesión')}{tab('registro', 'Registro')}</div>
          <form onSubmit={enviar} className="space-y-3">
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
