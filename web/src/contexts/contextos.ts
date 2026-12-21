import { createContext } from 'react'
import type { Credenciais, NovoAdmin, Usuario } from '../types/auth'

export interface EstadoAuth {
  usuario: Usuario | null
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
