import type { MotivoAcesso } from '../types/acesso'

/** Os mesmos textos da janela da catraca (seção 7), usados na tela Acessos e no Dashboard (REQ-19). */
export const TEXTO_DO_MOTIVO: Record<MotivoAcesso, string> = {
  OK: 'liberado',
  DESCONHECIDO: 'desconhecido',
  FRAUDE: 'foto ou tela detectada',
  INADIMPLENTE: 'mensalidade em atraso',
  INATIVO: 'aluno inativo',
  EXCLUIDO: 'aluno excluído',
  SEM_CONSENTIMENTO: 'sem consentimento',
  SEM_BIOMETRIA: 'biometria não cadastrada',
}
