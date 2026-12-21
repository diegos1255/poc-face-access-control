import type { ReactNode } from 'react'

/**
 * Moldura do login e do primeiro acesso (mesma do painel-nubank): painel roxo com a marca à esquerda e o
 * formulário num cartão branco à direita; no celular, a faixa roxa fica em cima.
 */
export function TelaDeEntrada({ titulo, descricao, children }: { titulo: string; descricao: string; children: ReactNode }) {
  return (
    <main className="grid min-h-screen bg-white text-zinc-900 md:grid-cols-2">
      <section className="relative flex flex-col justify-center gap-6 overflow-hidden bg-gradient-to-br from-purple-700 via-purple-800 to-purple-950 px-8 py-10 text-white md:px-14 md:py-14">
        <div aria-hidden="true" className="pointer-events-none absolute -top-24 -right-24 h-72 w-72 rounded-full bg-white/10" />
        <div aria-hidden="true" className="pointer-events-none absolute -bottom-32 -left-16 h-80 w-80 rounded-full bg-white/5" />
        <p className="relative text-4xl font-bold tracking-tight md:text-5xl">Academia</p>
        <div className="relative">
          <p className="max-w-sm text-lg text-purple-100 md:text-xl">Alunos e catraca com reconhecimento facial.</p>
          <p className="mt-3 text-sm text-purple-200">Os dados pessoais e o rosto ficam cifrados, só neste computador.</p>
        </div>
      </section>
      <section className="flex items-center justify-center bg-zinc-50 p-6 md:p-12">
        <div className="w-full max-w-md rounded-3xl border border-zinc-100 bg-white p-8 shadow-xl shadow-purple-900/5">
          <h1 className="text-2xl font-semibold text-zinc-900">{titulo}</h1>
          <p className="mt-2 mb-8 text-sm text-zinc-600">{descricao}</p>
          {children}
        </div>
      </section>
    </main>
  )
}
