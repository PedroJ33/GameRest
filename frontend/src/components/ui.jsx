// Piezas visuales compartidas. Mantener simples.
// Radios: rounded-card (24px) en contenedores, rounded-control (18px) en todo lo interactivo,
// rounded-nested (10px) en bloques dentro de una tarjeta.

export const Titulo = ({ children, accion }) => (
  <div className="mb-8 flex flex-wrap items-end justify-between gap-4">
    <h1 className="text-3xl font-semibold tracking-[-0.025em] text-balance text-ink sm:text-4xl">{children}</h1>
    {accion}
  </div>
)

export const Subtitulo = ({ children, className = '' }) => (
  <h2 className={`text-lg font-semibold tracking-[-0.01em] text-ink ${className}`}>{children}</h2>
)

export const Tarjeta = ({ children, className = '' }) => (
  <div className={`rounded-card border border-hairline bg-paper p-5 shadow-card ${className}`}>{children}</div>
)

// Bloque dentro de una tarjeta (lista, detalle): sin sombra, un tono por debajo.
export const Bloque = ({ children, className = '' }) => (
  <div className={`rounded-nested bg-surface-alt p-3 ${className}`}>{children}</div>
)

const botonBase =
  'inline-flex h-9 items-center justify-center gap-2 rounded-control px-4 text-sm font-medium whitespace-nowrap transition-colors duration-150 ease-out disabled:pointer-events-none disabled:opacity-50'

export const estilosBoton = {
  primario: 'bg-ink text-surface-alt hover:bg-ink-soft/85',
  // Tinta al 5 %: sobre papel equivale a #f5f5f5 y sobre el lienzo sigue siendo visible.
  secundario: 'bg-ink/5 text-ink hover:bg-ink/10',
  contorno: 'border border-hairline bg-transparent text-ink hover:bg-canvas',
  peligro: 'border border-hairline bg-transparent text-ember hover:bg-ember hover:text-paper hover:border-ember',
}

export const Boton = ({ variante = 'primario', className = '', ...props }) => (
  <button {...props} className={`${botonBase} ${estilosBoton[variante]} ${className}`} />
)

// Clase para Link/NavLink con aspecto de botón.
export const claseBoton = (variante = 'primario') => `${botonBase} ${estilosBoton[variante]}`

// Clase de los campos de texto: relleno gris en reposo, anillo fino al enfocar.
export const claseCampo =
  'w-full rounded-control border border-transparent bg-canvas px-3 py-2 text-sm text-ink outline-none transition-colors duration-150 placeholder:text-mid-gray focus:border-hairline focus:bg-paper focus-visible:outline-none focus:ring-2 focus:ring-ink/10 disabled:opacity-50'

const EtiquetaCampo = ({ children }) => <span className="mb-1.5 block text-sm font-medium text-ink">{children}</span>

export const Campo = ({ etiqueta, className = '', ...props }) => (
  <label className="block">
    <EtiquetaCampo>{etiqueta}</EtiquetaCampo>
    <input {...props} className={`${claseCampo} ${className}`} />
  </label>
)

export const AreaTexto = ({ etiqueta, className = '', ...props }) => (
  <label className="block">
    {etiqueta && <EtiquetaCampo>{etiqueta}</EtiquetaCampo>}
    <textarea {...props} className={`${claseCampo} rounded-nested ${className}`} />
  </label>
)

export const Selector = ({ etiqueta, children, className = '', ...props }) => (
  <label className="block">
    <EtiquetaCampo>{etiqueta}</EtiquetaCampo>
    <select {...props} className={`${claseCampo} ${className}`}>
      {children}
    </select>
  </label>
)

export const Aviso = ({ tipo = 'error', children }) =>
  children ? (
    <p
      role={tipo === 'error' ? 'alert' : 'status'}
      className={`flex items-start gap-2 rounded-nested border px-3 py-2 text-sm ${
        tipo === 'error' ? 'border-ember/25 bg-paper text-ember' : 'border-hairline bg-surface-alt text-ink'
      }`}
    >
      <span aria-hidden="true" className={`mt-1.5 size-1.5 shrink-0 rounded-full ${tipo === 'error' ? 'bg-ember' : 'bg-ink'}`} />
      {children}
    </p>
  ) : null

const estilosEtiqueta = {
  suave: 'bg-ink/5 text-ink-soft',
  solida: 'bg-ink-soft text-surface-alt',
  contorno: 'border border-hairline text-ink',
}

export const Etiqueta = ({ children, variante = 'suave' }) => (
  <span className={`inline-flex items-center rounded-control px-2 py-0.5 text-caption font-medium tracking-normal ${estilosEtiqueta[variante]}`}>
    {children}
  </span>
)

// Métrica: rótulo pequeño en mayúsculas y cifra grande con tracking cerrado.
export const Metrica = ({ etiqueta, valor, className = '' }) => (
  <div className={className}>
    <p className="text-caption font-medium text-mid-gray uppercase">{etiqueta}</p>
    <p className="mt-1 text-3xl font-semibold tracking-[-0.025em] text-ink tabular-nums">{valor}</p>
  </div>
)

export const Cargando = () => (
  <p role="status" className="py-12 text-center text-sm text-mid-gray">Cargando…</p>
)
