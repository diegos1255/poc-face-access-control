import { IconeOlho, IconeOlhoFechado } from './Icones'

/** Botão do "olhinho" (RT-10): mostra ou esconde valores sensíveis. */
export function OlhinhoToggle({ visivel, aoAlternar, carregando = false }: { visivel: boolean; aoAlternar: () => void; carregando?: boolean }) {
  const rotulo = visivel ? 'Esconder contato' : 'Mostrar contato'
  return (
    <button type="button" onClick={aoAlternar} aria-label={rotulo} title={rotulo} disabled={carregando} aria-pressed={visivel}
      className="flex h-10 w-10 items-center justify-center rounded-full border border-purple-100 text-purple-700 hover:bg-purple-50 focus-visible:outline-2 focus-visible:outline-purple-700 disabled:opacity-60">
      {visivel ? <IconeOlho /> : <IconeOlhoFechado />}
    </button>
  )
}
