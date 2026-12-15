// Piezas visuales compartidas. Mantener simples.
export const Titulo = ({ children, accion }) => (
  <div className="mb-6 flex items-center justify-between gap-4">
    <h1 className="text-3xl font-extrabold tracking-tight text-white">{children}</h1>
    {accion}
  </div>
)

export const Tarjeta = ({ children, className = '' }) => (
  <div className={`rounded-xl border border-ink-700 bg-ink-800 p-5 ${className}`}>{children}</div>
)

export const Boton = ({ variante = 'primario', className = '', ...props }) => {
  const estilos = {
    primario: 'bg-accent hover:bg-accent-hover text-white',
    secundario: 'bg-ink-700 hover:bg-ink-700/70 text-slate-200',
    peligro: 'bg-red-600 hover:bg-red-500 text-white',
  }
  return (
    <button
      {...props}
      className={`rounded-lg px-4 py-2 text-sm font-semibold transition disabled:opacity-50 ${estilos[variante]} ${className}`}
    />
  )
}

export const Campo = ({ etiqueta, ...props }) => (
  <label className="block text-sm">
    <span className="mb-1 block text-slate-400">{etiqueta}</span>
    <input {...props} className="w-full rounded-lg border border-ink-700 bg-ink-900 px-3 py-2 text-white outline-none focus:border-accent" />
  </label>
)

export const Selector = ({ etiqueta, children, ...props }) => (
  <label className="block text-sm">
    <span className="mb-1 block text-slate-400">{etiqueta}</span>
    <select {...props} className="w-full rounded-lg border border-ink-700 bg-ink-900 px-3 py-2 text-white outline-none focus:border-accent">
      {children}
    </select>
  </label>
)

export const Aviso = ({ tipo = 'error', children }) =>
  children ? (
    <p className={`rounded-lg px-4 py-2 text-sm ${tipo === 'error' ? 'bg-red-500/15 text-red-300' : 'bg-emerald-500/15 text-emerald-300'}`}>
      {children}
    </p>
  ) : null

export const Etiqueta = ({ children }) => (
  <span className="rounded-full bg-accent/20 px-2.5 py-0.5 text-xs font-medium text-accent-hover">{children}</span>
)

export const Cargando = () => <p className="py-10 text-center text-slate-500">Cargando…</p>
