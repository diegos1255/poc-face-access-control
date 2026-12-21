import type { Credenciais, Estado, NovoAdmin, Usuario } from '../types/auth'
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

export async function sair(): Promise<void> {
  await api.post('/auth/logout')
}
