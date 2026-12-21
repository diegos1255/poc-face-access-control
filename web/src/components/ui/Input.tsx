import { useId, useState, type InputHTMLAttributes } from 'react'
import { IconeOlho, IconeOlhoFechado } from './Icones'

interface Props extends InputHTMLAttributes<HTMLInputElement> {
  rotulo: string
  erro?: string
}

/**
 * Campo com rótulo e mensagem de erro ligada ao campo (acessibilidade). Campo de senha ganha o botão
 * "Mostrar senha" / "Esconder senha".
 */
export function Input({ rotulo, erro, id, type, className = '', ...resto }: Props) {
  const gerado = useId()
  const idDoCampo = id ?? gerado
  const idDoErro = `${idDoCampo}-erro`
  const ehSenha = type === 'password'
  const [senhaVisivel, setSenhaVisivel] = useState(false)
  return (
    <div className="flex flex-col gap-1.5">
      <div className="flex flex-col gap-1.5">
        <label htmlFor={idDoCampo} className="text-sm font-medium text-zinc-700">{rotulo}</label>
        <div className="relative">
          <input
            id={idDoCampo}
            type={ehSenha && senhaVisivel ? 'text' : type}
            {...resto}
            aria-invalid={erro ? true : undefined}
            aria-describedby={erro ? idDoErro : undefined}
            className={`w-full rounded-xl border bg-white px-3.5 py-2.5 text-sm text-zinc-900 placeholder:text-zinc-400 focus-visible:border-purple-600 focus-visible:outline-2 focus-visible:outline-purple-200 ${ehSenha ? 'pr-11' : ''} ${erro ? 'border-red-400' : 'border-zinc-300'} ${className}`}
          />
          {ehSenha && (
            <button type="button" onClick={() => setSenhaVisivel((v) => !v)} aria-controls={idDoCampo}
              aria-label={senhaVisivel ? 'Esconder senha' : 'Mostrar senha'}
              className="absolute inset-y-0 right-0 flex w-11 items-center justify-center rounded-r-xl text-zinc-500 hover:text-purple-700 focus-visible:outline-2 focus-visible:outline-purple-700">
              {senhaVisivel ? <IconeOlhoFechado /> : <IconeOlho />}
            </button>
          )}
        </div>
      </div>
      {erro && <p id={idDoErro} className="text-xs text-red-700">{erro}</p>}
    </div>
  )
}
