/** "Página X de Y" com anterior/próxima (1 = primeira); some com uma página só. */
export function Paginacao({ pagina, total, aoMudar }: { pagina: number; total: number; aoMudar: (pagina: number) => void }) {
  if (total <= 1) return null
  const botao = 'rounded-xl border border-purple-200 bg-white px-3 py-1.5 text-sm font-medium text-purple-800 hover:bg-purple-50 disabled:cursor-not-allowed disabled:opacity-40 focus-visible:outline-2 focus-visible:outline-purple-700'
  return (
    <nav aria-label="Paginação" className="mt-4 flex items-center justify-center gap-3">
      <button type="button" className={botao} disabled={pagina <= 1} onClick={() => aoMudar(pagina - 1)} aria-label="Página anterior">
        ‹ Anterior
      </button>
      <span className="text-sm text-zinc-600" aria-live="polite">Página {pagina} de {total}</span>
      <button type="button" className={botao} disabled={pagina >= total} onClick={() => aoMudar(pagina + 1)} aria-label="Próxima página">
        Próxima ›
      </button>
    </nav>
  )
}
