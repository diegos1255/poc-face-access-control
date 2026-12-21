import { useCallback, useMemo, useRef, useState, type ReactNode } from 'react'
import { ToastContexto, type TipoToast } from './contextos'

interface Toast {
  id: number
  mensagem: string
  tipo: TipoToast
}

const CORES: Record<TipoToast, string> = {
  erro: 'border-red-300 bg-red-50 text-red-800',
  sucesso: 'border-emerald-300 bg-emerald-50 text-emerald-800',
  info: 'border-zinc-300 bg-white text-zinc-800',
}

let proximoId = 1

/** Avisos curtos no canto da tela (RT-06). Somem sozinhos em 6 s ou no ×. */
export function ToastProvider({ children }: { children: ReactNode }) {
  const [toasts, setToasts] = useState<Toast[]>([])

  const abertos = useRef(new Set<string>())

  const fechar = useCallback((id: number) => setToasts((atual) => {
    const saindo = atual.find((t) => t.id === id)
    if (saindo) abertos.current.delete(saindo.mensagem)
    return atual.filter((t) => t.id !== id)
  }), [])

  const mostrar = useCallback((mensagem: string, tipo: TipoToast = 'erro') => {
    // o mesmo aviso já na tela não repete (ex.: "Sem permissão" da tela e do 403 de menu, REQ-17)
    if (abertos.current.has(mensagem)) return
    const id = proximoId++
    abertos.current.add(mensagem)
    setToasts((atual) => [...atual, { id, mensagem, tipo }])
    setTimeout(() => fechar(id), 6000)
  }, [fechar])

  const valor = useMemo(() => ({ mostrar }), [mostrar])
  return (
    <ToastContexto.Provider value={valor}>
      {children}
      <div className="fixed right-4 bottom-4 z-50 flex w-80 flex-col gap-2" aria-live="polite">
        {toasts.map((t) => (
          <div key={t.id} role={t.tipo === 'erro' ? 'alert' : 'status'}
            className={`flex items-start justify-between gap-3 rounded-lg border px-4 py-3 text-sm shadow-sm ${CORES[t.tipo]}`}>
            <span>{t.mensagem}</span>
            <button type="button" onClick={() => fechar(t.id)} aria-label="Fechar aviso" className="font-semibold">×</button>
          </div>
        ))}
      </div>
    </ToastContexto.Provider>
  )
}
