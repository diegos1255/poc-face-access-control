import { useEffect } from 'react'

export const LIMITE_DE_INATIVIDADE_MS = 15 * 60 * 1000
export const CHAVE_ULTIMA_ATIVIDADE = 'academia:ultima-atividade'
const CONFERIR_A_CADA_MS = 15_000
const EVENTOS = ['mousemove', 'mousedown', 'pointerdown', 'keydown', 'wheel', 'touchstart', 'scroll'] as const

/** Login e primeiro acesso começam o prazo do zero: um valor antigo não derruba quem acabou de entrar. */
export function marcarAtividadeAgora() {
  localStorage.setItem(CHAVE_ULTIMA_ATIVIDADE, String(Date.now()))
}

export function esquecerAtividade() {
  localStorage.removeItem(CHAVE_ULTIMA_ATIVIDADE)
}

function ultimaAtividade() {
  return Number(localStorage.getItem(CHAVE_ULTIMA_ATIVIDADE)) || Date.now()
}

/**
 * Chama `aoExpirar` depois de 15 min sem uso do painel (RT-08).
 * O instante da última atividade fica no localStorage: uso em qualquer aba vale para todas, e o relógio
 * é o de parede (conferido também ao voltar para a aba), então suspender o PC não estica o prazo.
 */
export function useInatividade(ativo: boolean, aoExpirar: () => void) {
  useEffect(() => {
    if (!ativo) return
    let marcadoEm = 0
    let expirou = false
    const marcar = () => {
      const agora = Date.now()
      if (agora - marcadoEm < 1000) return
      marcadoEm = agora
      localStorage.setItem(CHAVE_ULTIMA_ATIVIDADE, String(agora))
    }
    const conferir = () => {
      if (expirou || Date.now() - ultimaAtividade() < LIMITE_DE_INATIVIDADE_MS) return
      expirou = true
      aoExpirar()
    }
    const aoVoltar = () => document.visibilityState === 'visible' && conferir()

    // painel reaberto (navegador fechado sem Sair, aba recarregada): confere o prazo antes de renovar
    conferir()
    if (expirou) return
    marcar()
    const relogio = setInterval(conferir, CONFERIR_A_CADA_MS)
    EVENTOS.forEach((e) => window.addEventListener(e, marcar, { passive: true, capture: true }))
    document.addEventListener('visibilitychange', aoVoltar)
    window.addEventListener('focus', conferir)
    return () => {
      clearInterval(relogio)
      EVENTOS.forEach((e) => window.removeEventListener(e, marcar, { capture: true }))
      document.removeEventListener('visibilitychange', aoVoltar)
      window.removeEventListener('focus', conferir)
    }
  }, [ativo, aoExpirar])
}
