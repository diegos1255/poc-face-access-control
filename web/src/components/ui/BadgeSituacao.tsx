import type { SituacaoAluno, SituacaoBiometria } from '../../types/aluno'
import { TEXTO_DA_SITUACAO } from '../../utils/format'

const SITUACAO: Record<SituacaoAluno, { texto: string; cor: string }> = {
  ATIVO: { texto: TEXTO_DA_SITUACAO.ATIVO, cor: 'bg-emerald-50 text-emerald-800 ring-emerald-200' },
  INADIMPLENTE: { texto: TEXTO_DA_SITUACAO.INADIMPLENTE, cor: 'bg-amber-50 text-amber-800 ring-amber-200' },
  INATIVO: { texto: TEXTO_DA_SITUACAO.INATIVO, cor: 'bg-zinc-100 text-zinc-700 ring-zinc-200' },
  EXCLUIDO: { texto: TEXTO_DA_SITUACAO.EXCLUIDO, cor: 'bg-red-50 text-red-800 ring-red-200' },
}

const BIOMETRIA: Record<SituacaoBiometria, { texto: string; cor: string }> = {
  CADASTRADA: { texto: 'Biometria cadastrada', cor: 'bg-purple-100 text-purple-800 ring-purple-200' },
  PENDENTE: { texto: 'Biometria pendente', cor: 'bg-zinc-100 text-zinc-700 ring-zinc-200' },
}

function Selo({ texto, cor }: { texto: string; cor: string }) {
  return <span className={`inline-flex rounded-full px-2.5 py-0.5 text-xs font-medium ring-1 ${cor}`}>{texto}</span>
}

/** Situação do aluno sempre com texto (a cor não é a única pista). */
export function BadgeSituacao({ situacao }: { situacao: SituacaoAluno }) {
  return <Selo {...SITUACAO[situacao]} />
}

export function BadgeBiometria({ biometria }: { biometria: SituacaoBiometria }) {
  return <Selo {...BIOMETRIA[biometria]} />
}
