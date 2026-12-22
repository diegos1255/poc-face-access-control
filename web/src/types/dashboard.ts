import type { MotivoAcesso } from './acesso'

/** GET /api/dashboard: só contagens, sem nome, CPF ou id de aluno (REQ-19). */
export interface Dashboard {
  alunosPorSituacao: { ATIVO: number; INADIMPLENTE: number; INATIVO: number }
  biometria: { CADASTRADA: number; PENDENTE: number }
  acessosHoje: { liberados: number; negados: number }
  negadosHojePorMotivo: { motivo: MotivoAcesso; quantidade: number }[]
  /** Os 7 dias, do mais antigo a hoje (aaaa-mm-dd, horário de Brasília). */
  acessosUltimos7Dias: { data: string; liberados: number; negados: number }[]
}
