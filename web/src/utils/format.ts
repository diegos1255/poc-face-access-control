import type { SituacaoAluno } from '../types/aluno'

export const TEXTO_DA_SITUACAO: Record<SituacaoAluno, string> = {
  ATIVO: 'Ativo',
  INADIMPLENTE: 'Inadimplente',
  INATIVO: 'Inativo',
  EXCLUIDO: 'Excluído',
}

const SO_HORA = new Intl.DateTimeFormat('pt-BR', {
  hour: '2-digit', minute: '2-digit', second: '2-digit', timeZone: 'America/Sao_Paulo',
})
const SO_DIA = new Intl.DateTimeFormat('en-CA', { year: 'numeric', month: '2-digit', day: '2-digit', timeZone: 'America/Sao_Paulo' })

/** HH:mm:ss no fuso de São Paulo. */
export function formatHora(iso: string): string {
  return SO_HORA.format(new Date(iso))
}

/** Hoje em São Paulo, no formato aaaa-mm-dd (o do campo de data e da API). */
export function hojeEmSaoPaulo(): string {
  return SO_DIA.format(new Date())
}

const DATA_HORA = new Intl.DateTimeFormat('pt-BR', {
  day: '2-digit', month: '2-digit', year: 'numeric', hour: '2-digit', minute: '2-digit', timeZone: 'America/Sao_Paulo',
})

/** dd/MM/aaaa HH:mm no fuso de São Paulo (RT-07). */
export function formatDate(iso: string | null | undefined): string {
  if (!iso) return '—'
  return DATA_HORA.format(new Date(iso)).replace(',', '')
}

export function somenteDigitos(valor: string): string {
  return valor.replace(/\D/g, '')
}

/** 52998224725 → 529.982.247-25 (até 11 dígitos, completa conforme digita). */
export function mascararCpf(valor: string): string {
  const d = somenteDigitos(valor).slice(0, 11)
  return d.replace(/^(\d{3})(\d)/, '$1.$2').replace(/^(\d{3}\.\d{3})(\d)/, '$1.$2').replace(/^(\d{3}\.\d{3}\.\d{3})(\d)/, '$1-$2')
}

/** 11987654321 → (11) 98765-4321; 1133334444 → (11) 3333-4444. */
export function mascararTelefone(valor: string): string {
  const d = somenteDigitos(valor).slice(0, 11)
  if (d.length <= 2) return d.length ? `(${d}` : ''
  const meio = d.length === 11 ? 5 : 4
  const resto = d.slice(2)
  if (resto.length <= meio) return `(${d.slice(0, 2)}) ${resto}`
  return `(${d.slice(0, 2)}) ${resto.slice(0, meio)}-${resto.slice(meio)}`
}

/** aaaa-mm-dd (dia da API) → dd/MM, para eixos e resumos curtos. */
export function formatDiaMes(data: string): string {
  const [, mes, dia] = data.split('-')
  return `${dia}/${mes}`
}
