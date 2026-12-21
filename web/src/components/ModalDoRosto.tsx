import { useEffect, useState } from 'react'
import { IconeCamera } from './ui/Icones'
import { Modal } from './ui/Modal'

export const SEGUNDOS_DO_CADASTRO = 20

/**
 * Aberto enquanto a access-api espera o face-service: contagem regressiva do orçamento do cadastro (20 s).
 * Não fecha pelo usuário: o pedido continua de qualquer jeito.
 */
export function ModalDoRosto() {
  const [restantes, setRestantes] = useState(SEGUNDOS_DO_CADASTRO)
  useEffect(() => {
    const relogio = setInterval(() => setRestantes((s) => Math.max(0, s - 1)), 1000)
    return () => clearInterval(relogio)
  }, [])
  return (
    <Modal titulo="Olhe para a câmera do computador" aoFechar={() => undefined} semFechar>
      <div className="flex flex-col items-center gap-4 py-2 text-center">
        <span className="flex h-16 w-16 items-center justify-center rounded-full bg-purple-100 text-purple-700">
          <IconeCamera className="h-8 w-8" />
        </span>
        <p className="text-sm text-zinc-600">Fique de frente para a câmera, sem óculos escuros nem boné, até a janela da catraca terminar o cadastro.</p>
        <p className="text-4xl font-bold text-purple-800 tabular-nums" aria-live="polite" aria-label={`${restantes} segundos`}>{restantes}</p>
        <p className="text-xs text-zinc-500">segundos</p>
      </div>
    </Modal>
  )
}
