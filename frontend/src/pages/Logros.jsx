import { useEffect, useState } from 'react'
import api, { mensajeError } from '../lib/api'
import { Titulo, Tarjeta, Boton, Campo, Selector, Aviso, Etiqueta, Cargando } from '../components/ui'

const TIPOS = ['PARTIDAS_JUGADAS', 'VICTORIAS', 'HORAS_JUGADAS', 'NIVEL', 'PUNTAJE_HABILIDAD', 'TORNEOS_GANADOS']
const VACIO = { nombre: '', descripcion: '', tipo: TIPOS[0], valorObjetivo: '', puntos: '' }

export default function Logros() {
  const [lista, setLista] = useState(null)
  const [form, setForm] = useState(null) // null = oculto
  const [editId, setEditId] = useState(null)
  const [error, setError] = useState('')

  const cargar = () =>
    api.get('/logros').then((r) => setLista(r.data)).catch((e) => setError(mensajeError(e)))
  useEffect(() => { cargar() }, [])

  const abrir = (l) => {
    setError('')
    setEditId(l ? l.id : null)
    setForm(l
      ? { nombre: l.nombre, descripcion: l.descripcion, tipo: l.condicion.tipo, valorObjetivo: l.condicion.valorObjetivo, puntos: l.puntos }
      : VACIO)
  }
  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value })

  const guardar = async (e) => {
    e.preventDefault()
    setError('')
    const body = {
      nombre: form.nombre,
      descripcion: form.descripcion,
      condicion: { tipo: form.tipo, valorObjetivo: Number(form.valorObjetivo) },
      puntos: Number(form.puntos),
    }
    try {
      if (editId) await api.put(`/logros/${editId}`, body)
      else await api.post('/logros', body)
      setForm(null)
      cargar()
    } catch (err) {
      setError(mensajeError(err))
    }
  }

  const eliminar = async (l) => {
    if (!window.confirm(`¿Eliminar "${l.nombre}"?`)) return
    setError('')
    try {
      await api.delete(`/logros/${l.id}`)
      cargar()
    } catch (err) {
      setError(mensajeError(err))
    }
  }

  return (
    <div>
      <Titulo accion={!form && <Boton onClick={() => abrir(null)}>Nuevo logro</Boton>}>Logros</Titulo>
      <div className="space-y-4">
        <Aviso>{error}</Aviso>
        {form && (
          <Tarjeta>
            <form onSubmit={guardar} className="grid gap-3 sm:grid-cols-2">
              <Campo etiqueta="Nombre" required value={form.nombre} onChange={set('nombre')} />
              <Campo etiqueta="Puntos (> 0)" type="number" min="1" required value={form.puntos} onChange={set('puntos')} />
              <div className="sm:col-span-2">
                <Campo etiqueta="Descripción" required value={form.descripcion} onChange={set('descripcion')} />
              </div>
              <Selector etiqueta="Condición" value={form.tipo} onChange={set('tipo')}>
                {TIPOS.map((t) => <option key={t} value={t}>{t}</option>)}
              </Selector>
              <Campo etiqueta="Valor objetivo (> 0)" type="number" min="1" required value={form.valorObjetivo} onChange={set('valorObjetivo')} />
              <div className="flex gap-2 sm:col-span-2">
                <Boton type="submit">{editId ? 'Guardar' : 'Crear'}</Boton>
                <Boton type="button" variante="secundario" onClick={() => setForm(null)}>Cancelar</Boton>
              </div>
            </form>
          </Tarjeta>
        )}
        {!lista ? (
          <Cargando />
        ) : lista.length === 0 ? (
          <p className="py-10 text-center text-mid-gray">No hay logros.</p>
        ) : (
          <Tarjeta className="overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead className="text-caption font-medium uppercase text-mid-gray">
                <tr><th className="px-2 py-2.5">Nombre</th><th className="px-2 py-2.5">Descripción</th><th className="px-2 py-2.5">Condición</th><th className="px-2 py-2.5">Puntos</th><th className="px-2 py-2.5" /></tr>
              </thead>
              <tbody className="divide-y divide-hairline">
                {lista.map((l) => (
                  <tr key={l.id}>
                    <td className="px-2 py-2.5 font-semibold text-ink">{l.nombre}</td>
                    <td className="px-2 py-2.5 text-ink-soft">{l.descripcion}</td>
                    <td className="px-2 py-2.5"><Etiqueta>{l.condicion?.tipo} ≥ {l.condicion?.valorObjetivo}</Etiqueta></td>
                    <td className="px-2 py-2.5 font-semibold text-ink tabular-nums">{l.puntos}</td>
                    <td className="space-x-2 px-2 py-2.5 text-right">
                      <Boton variante="secundario" onClick={() => abrir(l)}>Editar</Boton>
                      <Boton variante="peligro" onClick={() => eliminar(l)}>Eliminar</Boton>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </Tarjeta>
        )}
      </div>
    </div>
  )
}
