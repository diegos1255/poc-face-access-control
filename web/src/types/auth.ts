/** O perfil de quem está logado; o que ele pode ver vem dos menus (REQ-17), nunca do código do perfil. */
export interface PerfilResumo {
  codigo: string
  nome: string
}

/** Espelha UsuarioResposta. */
export interface Usuario {
  id: string
  nome: string
  perfil: PerfilResumo
}

/** Espelha MenuResposta: um item de GET /api/menus. */
export interface MenuItem {
  codigo: string
  rotulo: string
  rota: string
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
