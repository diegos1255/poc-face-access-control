/** O aluno aberto em /alunos/detalhe sobrevive ao F5 por esta chave, presa à sessão do painel (REQ-18). */
export const CHAVE_ALUNO_ABERTO = 'academia:aluno-aberto'

export interface AlunoAberto {
  alunoId: string
  sessao: string
}

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i

/** Estado da navegação ou chave guardada: só vale com um UUID e a sessão atual. */
export function alunoDaSessao(valor: unknown, sessao: string | null): string | null {
  if (!sessao || typeof valor !== 'object' || valor === null) return null
  const { alunoId, sessao: deQual } = valor as Partial<AlunoAberto>
  return typeof alunoId === 'string' && UUID.test(alunoId) && deQual === sessao ? alunoId : null
}

/** O estado da navegação vale sobre a chave guardada (F5); os dois só valem na sessão atual. */
export function alunoAbertoAtual(estado: unknown, sessao: string | null): string | null {
  const veioNaNavegacao = typeof estado === 'object' && estado !== null && 'alunoId' in estado
  return alunoDaSessao(veioNaNavegacao ? estado : lerAlunoAberto(), sessao)
}

function lerAlunoAberto(): unknown {
  try {
    return JSON.parse(sessionStorage.getItem(CHAVE_ALUNO_ABERTO) ?? 'null')
  } catch {
    return null
  }
}

export function guardarAlunoAberto(aberto: AlunoAberto) {
  sessionStorage.setItem(CHAVE_ALUNO_ABERTO, JSON.stringify(aberto))
}

export function esquecerAlunoAberto() {
  sessionStorage.removeItem(CHAVE_ALUNO_ABERTO)
}
