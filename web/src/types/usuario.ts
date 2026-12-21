import type { Papel } from './auth'

/** Espelha UsuarioPainelResposta. */
export interface UsuarioPainel {
  id: string
  nome: string
  email: string
  papel: Papel
  ativo: boolean
}

export interface NovoUsuario {
  nome: string
  email: string
  senha: string
  papel: Papel
}
