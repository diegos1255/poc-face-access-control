import type { Dashboard } from '../types/dashboard'
import { formatDiaMes } from './format'
import { TEXTO_DO_MOTIVO } from './motivos'

/** Percentual inteiro, meio para cima (REQ-19): 1 de 3 dá 33 e 2 de 3 dá 67; a soma pode dar 99 ou 101. */
export function percentual(parte: number, total: number) {
  return Math.round((parte * 100) / total)
}

/** "1 inativo", "0 inativos", "3 ativos": 1 no singular, o resto no plural. */
export function quantidade(n: number, singular: string, plural: string) {
  return `${n} ${n === 1 ? singular : plural}`
}

export function textoDoMotivo(motivo: Dashboard['negadosHojePorMotivo'][number]['motivo']) {
  return TEXTO_DO_MOTIVO[motivo] ?? motivo
}

/** Os resumos dos gráficos para leitor de tela (REQ-19). */
export function resumoDaSituacao({ ATIVO, INADIMPLENTE, INATIVO }: Dashboard['alunosPorSituacao']) {
  return `Alunos por situação: ${quantidade(ATIVO, 'ativo', 'ativos')}, `
    + `${quantidade(INADIMPLENTE, 'inadimplente', 'inadimplentes')}, ${quantidade(INATIVO, 'inativo', 'inativos')}`
}

export function resumoDaBiometria({ CADASTRADA, PENDENTE }: Dashboard['biometria']) {
  return `Biometria: ${quantidade(CADASTRADA, 'cadastrada', 'cadastradas')}, ${quantidade(PENDENTE, 'pendente', 'pendentes')}`
}

export function resumoDosDias(dias: Dashboard['acessosUltimos7Dias']) {
  return 'Acessos nos últimos 7 dias: ' + dias
    .map((d) => `${formatDiaMes(d.data)}, ${quantidade(d.liberados, 'liberado', 'liberados')} e `
      + quantidade(d.negados, 'negado', 'negados'))
    .join('; ')
}

export function resumoDosMotivos(motivos: Dashboard['negadosHojePorMotivo']) {
  return 'Motivos de negação hoje: ' + motivos.map((m) => `${textoDoMotivo(m.motivo)} ${m.quantidade}`).join(', ')
}
