import { render } from '@testing-library/react'
import { AxiosError, AxiosHeaders } from 'axios'
import { MemoryRouter } from 'react-router'
import { Rotas } from '../App'
import { AuthProvider } from '../contexts/AuthProvider'
import { ToastProvider } from '../contexts/ToastProvider'
import * as auth from '../services/auth'
import type { MenuItem, Usuario } from '../types/auth'
import type { Aluno, AlunoDetalhe } from '../types/aluno'
import { CHAVE_ALUNO_ABERTO } from '../utils/alunoAberto'
import { CHAVE_SESSAO } from '../utils/sessaoDaAba'
import { Endereco } from './Endereco'

/** A aplicação inteira numa rota (com o estado da navegação, se houver), com os services mockados pelo teste. */
export function renderizar(caminho: string | { pathname: string; state: unknown } = '/') {
  return render(
    <ToastProvider>
      <AuthProvider>
        <MemoryRouter initialEntries={[caminho]}>
          <Rotas />
          <Endereco />
        </MemoryRouter>
      </AuthProvider>
    </ToastProvider>,
  )
}

/** Sessão do painel já aberta nesta aba (como depois do login). */
export const SESSAO = 'sessao-de-teste'

/** A sessão da aba guardada para o usuário (ADMIN por padrão), como depois do login. */
export function guardarSessao(usuarioId = ADMIN.id) {
  sessionStorage.setItem(CHAVE_SESSAO, JSON.stringify({ usuarioId, sessao: SESSAO }))
}

/** O detalhe recarregado (F5): o aluno vem da chave do sessionStorage, da mesma sessão. */
export function renderizarDetalhe(alunoId: string) {
  guardarSessao()
  sessionStorage.setItem(CHAVE_ALUNO_ABERTO, JSON.stringify({ alunoId, sessao: SESSAO }))
  return renderizar('/alunos/detalhe')
}

/** Erro do axios com o payload padrão da access-api (JS-14). */
export function erroDaApi(status: number, code: string, message: string, fieldErrors: { field: string; message: string }[] = [],
  outroAlunoId?: string) {
  const config = { headers: new AxiosHeaders() }
  return new AxiosError(message, String(status), config, null, {
    status, statusText: '', headers: {}, config,
    data: { timestamp: '2026-12-21T10:00:00-03:00', status, code, message, fieldErrors, ...(outroAlunoId ? { outroAlunoId } : {}) },
  })
}

export const ADMIN: Usuario = { id: 'u-admin', nome: 'Diego', perfil: { codigo: 'ADMIN', nome: 'Administrador' } }
export const RECEPCAO: Usuario = { id: 'u-ana', nome: 'Ana', perfil: { codigo: 'RECEPCAO', nome: 'Recepção' } }

export const MENU_DASHBOARD: MenuItem = { codigo: 'DASHBOARD', rotulo: 'Dashboard', rota: '/dashboard' }
export const MENU_ALUNOS: MenuItem = { codigo: 'ALUNOS', rotulo: 'Alunos', rota: '/alunos' }
export const MENU_ACESSOS: MenuItem = { codigo: 'ACESSOS', rotulo: 'Acessos', rota: '/acessos' }
export const MENU_USUARIOS: MenuItem = { codigo: 'USUARIOS', rotulo: 'Usuários', rota: '/usuarios' }

/** Os menus da V5 de cada perfil, sem o Dashboard da V6 (os testes do dashboard o passam); o painel só segue a API. */
function menusDaCarga(usuario: Usuario) {
  return usuario.perfil.codigo === 'ADMIN' ? [MENU_ALUNOS, MENU_ACESSOS, MENU_USUARIOS] : [MENU_ALUNOS, MENU_ACESSOS]
}

/** Exige `vi.mock('../services/auth')` no teste. */
export function logadoComo(usuario: Usuario, menus: MenuItem[] = menusDaCarga(usuario)) {
  vi.mocked(auth.estado).mockResolvedValue({ primeiroAcesso: false, usuario })
  vi.mocked(auth.menus).mockResolvedValue(menus)
  vi.mocked(auth.sair).mockResolvedValue()
}

export const JOAO_ID = '7c2a9d5f-3d2b-4b62-8e2f-1d0e6f8b2c34'

export const MARIA: Aluno = {
  id: '6b1f8f4e-2c1a-4a51-9d1e-0c9d5e7a1b23', nome: 'Maria Souza', cpfMascarado: '***.982.247-**', situacao: 'ATIVO', biometria: 'PENDENTE',
  criadoEm: '2026-12-21T13:05:00Z',
}

export const MARIA_DETALHE: AlunoDetalhe = {
  id: MARIA.id, nome: 'Maria Souza', cpfMascarado: '***.982.247-**', situacao: 'ATIVO', biometria: 'PENDENTE',
  consentimento: { versaoTermo: '2026-12-v1', aceitoEm: '2026-12-21T13:05:00Z', revogadoEm: null, vigente: true },
}
