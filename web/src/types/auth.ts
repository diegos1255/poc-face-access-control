export type Papel = 'ADMIN' | 'RECEPCAO'

/** Espelha UsuarioResposta. */
export interface Usuario {
  id: string
  nome: string
  papel: Papel
}

export interface Estado {
  primeiroAcesso: boolean
  usuario: Usuario | null
}

export interface Credenciais {
  email: string
  senha: string
}

export interface NovoAdmin extends Credenciais {
  nome: string
}
