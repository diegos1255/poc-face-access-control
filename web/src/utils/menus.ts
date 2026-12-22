import type { MenuItem } from '../types/auth'

/** As telas deste painel: as rotas do App e os menus do banco com tela usam estas mesmas constantes (REQ-17). */
export const TELAS = {
  /** A primeira tela dos perfis da carga (menu DASHBOARD com ordem 0, REQ-19). */
  dashboard: '/dashboard',
  alunos: '/alunos',
  novoAluno: '/alunos/novo',
  /** Detalhe do aluno: o id vai no estado da navegação, nunca na URL (REQ-18). */
  detalheAluno: '/alunos/detalhe',
  acessos: '/acessos',
  usuarios: '/usuarios',
} as const

/** Rotas de menu com tela; um menu do banco com outra rota não aparece no topo. */
const ROTAS_DE_MENU: string[] = [TELAS.dashboard, TELAS.alunos, TELAS.acessos, TELAS.usuarios]

export function menusComTela(menus: MenuItem[]) {
  return menus.filter((m) => ROTAS_DE_MENU.includes(m.rota))
}

/** A primeira tela do perfil, na ordem da API; null quando o perfil não tem nenhuma tela. */
export function rotaPadrao(menus: MenuItem[]) {
  return menusComTela(menus)[0]?.rota ?? null
}

/** A rota de um menu ou uma subrota dela (`/alunos/novo` e `/alunos/detalhe` seguem `/alunos`). */
export function rotaPermitida(menus: MenuItem[], caminho: string) {
  return menus.some((m) => caminho === m.rota || caminho.startsWith(`${m.rota}/`))
}
