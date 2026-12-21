import { useId, type SelectHTMLAttributes } from 'react'

interface Props extends SelectHTMLAttributes<HTMLSelectElement> {
  rotulo: string
  opcoes: { valor: string; texto: string }[]
  erro?: string
}

/** Lista de escolha com rótulo, no mesmo estilo do Input. */
export function Select({ rotulo, opcoes, erro, id, className = '', ...resto }: Props) {
  const gerado = useId()
  const idDoCampo = id ?? gerado
  const idDoErro = `${idDoCampo}-erro`
  return (
    <div className="flex flex-col gap-1.5">
      <label htmlFor={idDoCampo} className="text-sm font-medium text-zinc-700">{rotulo}</label>
      <select id={idDoCampo} {...resto} aria-invalid={erro ? true : undefined} aria-describedby={erro ? idDoErro : undefined}
        className={`w-full rounded-xl border bg-white px-3.5 py-2.5 text-sm text-zinc-900 focus-visible:border-purple-600 focus-visible:outline-2 focus-visible:outline-purple-200 disabled:opacity-60 ${erro ? 'border-red-400' : 'border-zinc-300'} ${className}`}>
        {opcoes.map((o) => <option key={o.valor} value={o.valor}>{o.texto}</option>)}
      </select>
      {erro && <p id={idDoErro} className="text-xs text-red-700">{erro}</p>}
    </div>
  )
}
