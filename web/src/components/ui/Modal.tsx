import { useEffect, useId, useRef, type ReactNode } from 'react'

const FOCAVEIS = 'a[href], button:not([disabled]), input:not([disabled]), select, textarea, [tabindex]:not([tabindex="-1"])'

/**
 * Janela sobre a tela: fecha pelo botão, pelo Esc ou clicando fora (`semFechar`: só fecha quem abriu, ex.: espera do cadastro do rosto). O foco vai para o Fechar, o Tab fica
 * preso dentro da janela e a página de trás não rola; ao fechar, o foco volta para quem abriu.
 */
export function Modal({ titulo, aoFechar, semFechar = false, children }: { titulo: string; aoFechar: () => void; semFechar?: boolean; children: ReactNode }) {
  const idDoTitulo = useId()
  const janela = useRef<HTMLDivElement>(null)
  const fechar = useRef<HTMLButtonElement>(null)
  // quem abre costuma passar uma função nova a cada render: o efeito lê a última pela ref e monta uma vez só
  // (senão o foco voltaria para a própria janela, e não para quem abriu)
  const aoFecharAtual = useRef(aoFechar)
  useEffect(() => {
    aoFecharAtual.current = aoFechar
  })

  useEffect(() => {
    const anterior = document.activeElement as HTMLElement | null
    const rolagem = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    ;(fechar.current ?? janela.current)?.focus()
    const tecla = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        if (!semFechar) aoFecharAtual.current()
        return
      }
      if (e.key !== 'Tab' || !janela.current) return
      const focaveis = [...janela.current.querySelectorAll<HTMLElement>(FOCAVEIS)]
      const primeiro = focaveis[0]
      const ultimo = focaveis[focaveis.length - 1]
      const fora = !janela.current.contains(document.activeElement)
      if (e.shiftKey && (fora || document.activeElement === primeiro)) {
        e.preventDefault()
        ultimo?.focus()
      } else if (!e.shiftKey && (fora || document.activeElement === ultimo)) {
        e.preventDefault()
        primeiro?.focus()
      }
    }
    document.addEventListener('keydown', tecla)
    return () => {
      document.removeEventListener('keydown', tecla)
      document.body.style.overflow = rolagem
      anterior?.focus()
    }
  }, [semFechar])

  return (
    <div className="fixed inset-0 z-40 flex items-center justify-center bg-purple-950/40 p-4 backdrop-blur-sm" onClick={semFechar ? undefined : aoFechar}>
      <div ref={janela} tabIndex={-1} role="dialog" aria-modal="true" aria-labelledby={idDoTitulo} onClick={(e) => e.stopPropagation()}
        className="flex max-h-[85vh] w-full max-w-lg flex-col overflow-hidden rounded-3xl bg-white shadow-2xl">
        <div className="flex items-center justify-between gap-4 bg-gradient-to-r from-purple-700 to-purple-900 px-6 py-4 text-white">
          <h2 id={idDoTitulo} className="text-lg font-semibold">{titulo}</h2>
          {!semFechar && (
            <button ref={fechar} type="button" onClick={aoFechar}
              className="rounded-full px-3 py-1 text-sm font-medium text-purple-100 hover:bg-white/15 focus-visible:outline-2 focus-visible:outline-white">
              Fechar
            </button>
          )}
        </div>
        <div className="overflow-y-auto p-6">{children}</div>
      </div>
    </div>
  )
}
