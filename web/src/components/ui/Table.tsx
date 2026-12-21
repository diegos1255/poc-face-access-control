import type { ReactNode } from 'react'

export interface Coluna<T> {
  titulo: string
  valor: (linha: T) => ReactNode
  alinhamento?: 'esquerda' | 'direita'
}

interface Props<T> {
  colunas: Coluna<T>[]
  linhas: T[]
  chave: (linha: T, i: number) => string
  vazio: string
  /** Enquanto carrega: linhas de esqueleto no lugar da mensagem de vazio. */
  carregando?: boolean
}

/** Tabela simples; `vazio` aparece quando não há linhas. */
export function Table<T>({ colunas, linhas, chave, vazio, carregando = false }: Props<T>) {
  const alinharTitulo = (c: Coluna<T>) => (c.alinhamento === 'direita' ? 'text-right' : '')
  if (carregando && !linhas.length) {
    return (
      <div aria-busy="true" aria-label="Carregando" className="flex flex-col gap-2 rounded-2xl border border-zinc-100 bg-white p-4 shadow-sm">
        {[0, 1, 2].map((i) => <div key={i} className="h-8 rounded-lg bg-purple-50 motion-safe:animate-pulse" />)}
      </div>
    )
  }
  if (!linhas.length) return <p className="rounded-2xl border border-zinc-100 bg-white p-6 text-sm text-zinc-500 shadow-sm">{vazio}</p>
  return (
    <div className="overflow-x-auto rounded-2xl border border-zinc-100 bg-white shadow-sm">
      <table className="w-full text-sm">
        <thead className="bg-purple-50/60 text-left text-zinc-600">
          <tr>
            {colunas.map((c) => (
              <th key={c.titulo} scope="col" className={`px-4 py-3 font-medium ${alinharTitulo(c)}`}>{c.titulo}</th>
            ))}
          </tr>
        </thead>
        <tbody>
          {linhas.map((linha, i) => (
            <tr key={chave(linha, i)} className="border-t border-zinc-100 hover:bg-purple-50/40">
              {colunas.map((c) => (
                <td key={c.titulo} className={`px-4 py-2.5 ${c.alinhamento === 'direita' ? 'text-right tabular-nums' : ''}`}>{c.valor(linha)}</td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
