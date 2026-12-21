import { createContext } from 'react'
import type { Credenciais, MenuItem, NovoAdmin, Usuario } from '../types/auth'

export interface EstadoAuth {
  usuario: Usuario | null
  /** Os menus do perfil (GET /api/menus): decidem o topo e as rotas que abrem (REQ-17). */
  menus: MenuItem[]
  /** Gerado a cada login; o aluno aberto em /alunos/detalhe só vale nesta sessão (REQ-18). */
  sessao: string | null
  /** Pede os menus de novo (o perfil pode ter perdido um no meio da sessão); null se a API falhou. */
  recarregarMenus: () => Promise<MenuItem[] | null>
  primeiroAcesso: boolean
  carregando: boolean
  /** Falha ao descobrir a sessão na abertura (access-api ou banco fora). */
  erroAoCarregar: string | null
  tentarDeNovo: () => void
  entrar: (credenciais: Credenciais) => Promise<void>
  criarPrimeiroAdmin: (dados: NovoAdmin) => Promise<void>
  sair: (motivo?: string) => Promise<void>
  /** Mensagem a mostrar na tela de login (ex.: sessão expirada). */
  aviso: string | null
}

export type TipoToast = 'erro' | 'sucesso' | 'info'

export interface EstadoToast {
  mostrar: (mensagem: string, tipo?: TipoToast) => void
}

export const AuthContexto = createContext<EstadoAuth | null>(null)
export const ToastContexto = createContext<EstadoToast | null>(null)
