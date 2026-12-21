import { esquecerAlunoAberto } from './alunoAberto'

/** A sessão do painel nesta aba, presa ao usuário: {usuarioId, sessao} (REQ-18). */
export const CHAVE_SESSAO = 'academia:sessao'

/** Gerada a cada login; esquece o aluno aberto de antes. */
export function sessaoNova(usuarioId: string) {
  esquecerAlunoAberto()
  const sessao = crypto.randomUUID()
  sessionStorage.setItem(CHAVE_SESSAO, JSON.stringify({ usuarioId, sessao }))
  return sessao
}

/**
 * Ao recarregar a página (F5) a sessão da aba continua a mesma; numa aba nova, ou se o cookie agora é de outro
 * usuário (saiu e entrou em outra aba), começa outra e o aluno aberto é esquecido.
 */
export function sessaoDaAba(usuarioId: string) {
  try {
    const guardada = JSON.parse(sessionStorage.getItem(CHAVE_SESSAO) ?? 'null')
    if (guardada?.usuarioId === usuarioId && typeof guardada.sessao === 'string') return guardada.sessao as string
  } catch {
    // valor quebrado: começa outra sessão
  }
  return sessaoNova(usuarioId)
}

/** Todo fim de sessão (Sair, inatividade, 401) esquece o aluno aberto. */
export function encerrarSessaoDaAba() {
  esquecerAlunoAberto()
  sessionStorage.removeItem(CHAVE_SESSAO)
}
