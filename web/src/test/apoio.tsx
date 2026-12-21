import { render } from '@testing-library/react'
import { AxiosError, AxiosHeaders } from 'axios'
import { MemoryRouter } from 'react-router'
import { Rotas } from '../App'
import { AuthProvider } from '../contexts/AuthProvider'
import { ToastProvider } from '../contexts/ToastProvider'
import * as auth from '../services/auth'
import type { Usuario } from '../types/auth'
import type { Aluno, AlunoDetalhe } from '../types/aluno'

/** A aplicação inteira numa rota, com os services mockados pelo teste. */
export function renderizar(caminho = '/') {
  return render(
    <ToastProvider>
      <AuthProvider>
        <MemoryRouter initialEntries={[caminho]}>
          <Rotas />
        </MemoryRouter>
      </AuthProvider>
    </ToastProvider>,
  )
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

export const ADMIN: Usuario = { id: 'u-admin', nome: 'Diego', papel: 'ADMIN' }
export const RECEPCAO: Usuario = { id: 'u-ana', nome: 'Ana', papel: 'RECEPCAO' }

/** Exige `vi.mock('../services/auth')` no teste. */
export function logadoComo(usuario: Usuario) {
  vi.mocked(auth.estado).mockResolvedValue({ primeiroAcesso: false, usuario })
  vi.mocked(auth.sair).mockResolvedValue()
}

export const MARIA: Aluno = {
  id: 'a-maria', nome: 'Maria Souza', cpfMascarado: '***.982.247-**', situacao: 'ATIVO', biometria: 'PENDENTE',
  criadoEm: '2026-12-21T13:05:00Z',
}

export const MARIA_DETALHE: AlunoDetalhe = {
  id: 'a-maria', nome: 'Maria Souza', cpfMascarado: '***.982.247-**', situacao: 'ATIVO', biometria: 'PENDENTE',
  consentimento: { versaoTermo: '2026-12-v1', aceitoEm: '2026-12-21T13:05:00Z', revogadoEm: null, vigente: true },
}
