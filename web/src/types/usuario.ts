/** Espelha PerfilResposta (GET /api/perfis). */
export interface Perfil {
  id: string
  codigo: string
  nome: string
}

/** Espelha UsuarioPainelResposta. */
export interface UsuarioPainel {
  id: string
  nome: string
  email: string
  perfil: Perfil
  ativo: boolean
}

export interface NovoUsuario {
  nome: string
  email: string
  senha: string
  perfilId: string
}
