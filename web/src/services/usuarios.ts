import type { NovoUsuario, Perfil, UsuarioPainel } from '../types/usuario'
import { api } from './api'

export async function listarUsuarios(): Promise<UsuarioPainel[]> {
  return (await api.get<UsuarioPainel[]>('/usuarios')).data
}

export async function listarPerfis(): Promise<Perfil[]> {
  return (await api.get<Perfil[]>('/perfis')).data
}

export async function criarUsuario(dados: NovoUsuario): Promise<UsuarioPainel> {
  return (await api.post<UsuarioPainel>('/usuarios', dados)).data
}

export async function alterarAtivo(id: string, ativo: boolean): Promise<UsuarioPainel> {
  return (await api.patch<UsuarioPainel>(`/usuarios/${id}`, { ativo })).data
}
