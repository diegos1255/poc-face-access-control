import type { Credenciais, Estado, MenuItem, NovoAdmin, Usuario } from '../types/auth'
import { api } from './api'

/** Também entrega o cookie XSRF-TOKEN que os POSTs precisam. */
export async function estado(): Promise<Estado> {
  return (await api.get<Estado>('/auth/estado')).data
}

export async function entrar(credenciais: Credenciais): Promise<Usuario> {
  return (await api.post<Usuario>('/auth/login', credenciais)).data
}

export async function criarPrimeiroAdmin(dados: NovoAdmin): Promise<void> {
  await api.post('/auth/primeiro-acesso', dados)
}

/** Os menus do perfil de quem está logado, na ordem do banco (REQ-17). */
export async function menus(): Promise<MenuItem[]> {
  return (await api.get<MenuItem[]>('/menus')).data
}

export async function sair(): Promise<void> {
  await api.post('/auth/logout')
}
