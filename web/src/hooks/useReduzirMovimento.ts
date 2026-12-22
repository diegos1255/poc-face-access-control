import { useSyncExternalStore } from 'react'

const CONSULTA = '(prefers-reduced-motion: reduce)'

function consulta() {
  return typeof window.matchMedia === 'function' ? window.matchMedia(CONSULTA) : null
}

function assinar(avisar: () => void) {
  const mq = consulta()
  mq?.addEventListener('change', avisar)
  return () => mq?.removeEventListener('change', avisar)
}

/** O sistema pede "reduzir movimento": os gráficos do Recharts ficam sem animação (RT-11). */
export function useReduzirMovimento() {
  return useSyncExternalStore(assinar, () => consulta()?.matches ?? false)
}
