export type SituacaoAluno = 'ATIVO' | 'INADIMPLENTE' | 'INATIVO' | 'EXCLUIDO'
export type SituacaoBiometria = 'PENDENTE' | 'CADASTRADA'

/** Espelha AlunoResposta. */
export interface Aluno {
  id: string
  nome: string
  cpfMascarado: string
  situacao: SituacaoAluno
  biometria: SituacaoBiometria
  criadoEm: string
}

export interface Consentimento {
  versaoTermo: string
  aceitoEm: string
  revogadoEm: string | null
  vigente: boolean
}

/** Espelha AlunoDetalheResposta. */
export interface AlunoDetalhe {
  id: string
  nome: string
  /** Nulo no aluno excluído (dados pessoais apagados). */
  cpfMascarado: string | null
  situacao: SituacaoAluno
  biometria: SituacaoBiometria
  consentimento: Consentimento | null
}

export interface Contato {
  telefone: string | null
  email: string | null
}

export interface NovoAluno {
  nome: string
  cpf: string
  telefone: string | null
  email: string | null
  consentimentoBiometria: boolean
  versaoTermo: string
}

export interface Termo {
  versao: string
  texto: string
}
