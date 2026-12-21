import type { Acesso } from '../types/acesso'
import { api } from './api'

/** Passagens do dia (aaaa-mm-dd, horário de Brasília), mais recentes primeiro, até 200. */
export async function listarAcessos(data: string): Promise<Acesso[]> {
  return (await api.get<Acesso[]>('/acessos', { params: { data } })).data
}
