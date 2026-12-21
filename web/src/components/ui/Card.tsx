import type { ReactNode } from 'react'

/** Bloco branco das telas logadas (mesmo cartão do painel-nubank). */
export function Card({ titulo, children, className = '' }: { titulo?: string; children: ReactNode; className?: string }) {
  return (
    <section aria-label={titulo} className={`rounded-2xl border border-zinc-100 bg-white p-6 shadow-sm ${className}`}>
      {titulo && <h2 className="mb-4 text-lg font-semibold text-zinc-900">{titulo}</h2>}
      {children}
    </section>
  )
}
