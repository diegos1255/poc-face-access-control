import { isAxiosError } from 'axios'
import type { ApiErro } from '../types/api'

export interface ErroDaTela {
  mensagem: string
  campos: Record<string, string>
  codigo?: string
  outroAlunoId?: string
}

export const MUITAS_TENTATIVAS = 'Muitas tentativas. Tente de novo em 15 minutos.'
export const RECONHECIMENTO_INDISPONIVEL = 'Serviço de reconhecimento indisponível'
export const SEM_PERMISSAO = 'Sem permissão'
/** Código do 403 de menu que o perfil não tem (REQ-17). */
export const CODIGO_SEM_PERMISSAO = 'SEM_PERMISSAO'
const SEM_CONEXAO = 'Não foi possível falar com o painel. Confira se o docker compose está no ar.'

/** Traduz qualquer erro da API para a mensagem e os campos que a tela mostra (RT-06). */
export function extractApiError(erro: unknown): ErroDaTela {
  if (isAxiosError<ApiErro>(erro)) {
    const corpo = erro.response?.data
    if (erro.response?.status === 429) return { mensagem: MUITAS_TENTATIVAS, campos: {}, codigo: corpo?.code }
    if (erro.response?.status === 403 && corpo?.code === CODIGO_SEM_PERMISSAO) return { mensagem: SEM_PERMISSAO, campos: {}, codigo: corpo.code }
    if (corpo && typeof corpo === 'object' && typeof corpo.message === 'string') {
      const campos: Record<string, string> = {}
      for (const { field, message } of corpo.fieldErrors ?? []) campos[field] ??= message
      return { mensagem: corpo.message, campos, codigo: corpo.code, outroAlunoId: corpo.outroAlunoId }
    }
    // sem resposta, ou o nginx sem a access-api atrás (502/503/504 com página HTML)
    if (!erro.response || [502, 503, 504].includes(erro.response.status)) return { mensagem: SEM_CONEXAO, campos: {} }
  }
  return { mensagem: 'Erro inesperado. Tente de novo.', campos: {} }
}
