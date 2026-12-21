export type ResultadoAcesso = 'LIBERADO' | 'NEGADO'
export type MotivoAcesso =
  | 'OK' | 'DESCONHECIDO' | 'FRAUDE' | 'INADIMPLENTE' | 'INATIVO' | 'EXCLUIDO' | 'SEM_CONSENTIMENTO' | 'SEM_BIOMETRIA'

/** Uma passagem na catraca (GET /api/acessos). */
export interface Acesso {
  id: string
  alunoId: string | null
  primeiroNome: string | null
  resultado: ResultadoAcesso
  motivo: MotivoAcesso
  semelhanca: number | null
  vivacidade: number | null
  ocorridoEm: string
}
