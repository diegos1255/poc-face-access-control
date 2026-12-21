import type { ButtonHTMLAttributes } from 'react'

type Variante = 'primario' | 'secundario' | 'perigo'

const ESTILOS: Record<Variante, string> = {
  primario: 'bg-purple-700 text-white shadow-sm shadow-purple-700/20 hover:bg-purple-800',
  secundario: 'border border-purple-200 bg-white text-purple-800 hover:bg-purple-50',
  perigo: 'bg-red-600 text-white hover:bg-red-700',
}

interface Props extends ButtonHTMLAttributes<HTMLButtonElement> {
  variante?: Variante
  carregando?: boolean
}

export function Button({ variante = 'primario', carregando = false, disabled, className = '', children, ...resto }: Props) {
  return (
    <button
      type="button"
      {...resto}
      disabled={disabled || carregando}
      aria-busy={carregando || undefined}
      className={`rounded-xl px-4 py-2.5 text-sm font-semibold focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-purple-700 disabled:cursor-not-allowed disabled:opacity-60 motion-safe:transition-colors ${ESTILOS[variante]} ${className}`}
    >
      {carregando ? 'Aguarde…' : children}
    </button>
  )
}
