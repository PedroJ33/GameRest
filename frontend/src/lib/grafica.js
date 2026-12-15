import { createElement } from 'react'

// Estilo común de las gráficas (Recharts): monocromático, sin color de marca.
// Series en escala de grises de más oscura a más clara; el rojo no se usa en datos.
export const GRISES = ['#0a0a0a', '#525252', '#a3a3a3', '#d4d4d4', '#262626', '#737373']
export const SERIE = GRISES[0]
export const SERIE_2 = GRISES[2]

export const REJILLA = { stroke: '#e5e5e5', strokeDasharray: '3 3' }
export const EJE = { stroke: '#737373', fontSize: 12, tickLine: false, axisLine: { stroke: '#e5e5e5' } }

export const TOOLTIP = {
  contentStyle: {
    background: '#ffffff',
    border: '1px solid #e5e5e5',
    borderRadius: 10,
    boxShadow: '0 1px 3px rgba(0,0,0,0.1), 0 1px 2px -1px rgba(0,0,0,0.1)',
    fontSize: 13,
  },
  itemStyle: { color: '#0a0a0a' },
  labelStyle: { color: '#737373', fontWeight: 500 },
  cursor: { fill: '#f5f5f5' },
}

// Recharts pinta el texto de la leyenda con el color de la serie; con grises claros
// quedaría ilegible, así que el texto siempre va en tinta y solo el icono lleva el gris.
export const LEYENDA = {
  wrapperStyle: { fontSize: 13 },
  iconType: 'circle',
  iconSize: 8,
  formatter: (valor) => createElement('span', { style: { color: '#0a0a0a' } }, valor),
}
