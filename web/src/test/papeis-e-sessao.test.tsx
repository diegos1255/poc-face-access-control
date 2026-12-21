import { act, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { AVISO_INATIVIDADE } from '../components/Layout'
import { AVISO_SESSAO_EXPIRADA } from '../contexts/AuthProvider'
import { CHAVE_ULTIMA_ATIVIDADE, LIMITE_DE_INATIVIDADE_MS } from '../hooks/useInatividade'
import * as alunos from '../services/alunos'
import { EVENTO_SESSAO_EXPIRADA } from '../services/api'
import * as auth from '../services/auth'
import * as usuarios from '../services/usuarios'
import { ADMIN, erroDaApi, logadoComo, RECEPCAO, renderizar } from './apoio'

vi.mock('../services/auth')
vi.mock('../services/alunos')
vi.mock('../services/usuarios')

describe('REQ-10 papéis e sessão', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    localStorage.clear()
    vi.mocked(alunos.listarAlunos).mockResolvedValue({ itens: [], pagina: 0, tamanho: 20, totalItens: 0, totalPaginas: 0 })
    vi.mocked(usuarios.listarUsuarios).mockResolvedValue([
      { id: ADMIN.id, nome: 'Diego', email: 'diego@academia.local', papel: 'ADMIN', ativo: true },
      { id: RECEPCAO.id, nome: 'Ana', email: 'ana@academia.local', papel: 'RECEPCAO', ativo: true },
    ])
  })
  afterEach(() => vi.useRealTimers())

  it('RECEPCAO não vê "Usuários" no menu e, abrindo /usuarios direto, volta para Alunos com "Sem permissão"', async () => {
    logadoComo(RECEPCAO)
    renderizar('/usuarios')

    expect(await screen.findByRole('heading', { name: 'Alunos' })).toBeInTheDocument()
    expect(screen.getByRole('alert')).toHaveTextContent('Sem permissão')
    expect(within(screen.getByRole('list', { name: 'Telas' })).queryByRole('link', { name: 'Usuários' })).not.toBeInTheDocument()
    expect(usuarios.listarUsuarios).not.toHaveBeenCalled()
  })

  it('ADMIN vê "Usuários", cria um usuário RECEPCAO e a lista é recarregada', async () => {
    logadoComo(ADMIN)
    vi.mocked(usuarios.criarUsuario).mockResolvedValue({ id: 'u-novo', nome: 'Bia', email: 'bia@academia.local', papel: 'RECEPCAO', ativo: true })
    renderizar('/alunos')

    await userEvent.click(await screen.findByRole('link', { name: 'Usuários' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Novo usuário' }))
    const modal = screen.getByRole('dialog', { name: 'Novo usuário' })
    await userEvent.type(within(modal).getByLabelText('Nome'), 'Bia')
    await userEvent.type(within(modal).getByLabelText('E-mail'), 'bia@academia.local')
    await userEvent.type(within(modal).getByLabelText('Senha'), 'Recepcao123')
    await userEvent.click(within(modal).getByRole('button', { name: 'Criar usuário' }))

    expect(await screen.findByText('Usuário criado')).toBeInTheDocument()
    expect(usuarios.criarUsuario).toHaveBeenCalledWith({ nome: 'Bia', email: 'bia@academia.local', senha: 'Recepcao123', papel: 'RECEPCAO' })
    expect(usuarios.listarUsuarios).toHaveBeenCalledTimes(2)
  })

  it('desativar pede confirmação e mostra o erro da API', async () => {
    logadoComo(ADMIN)
    vi.mocked(usuarios.alterarAtivo).mockRejectedValue(erroDaApi(422, 'ULTIMO_ADMIN', 'o painel precisa de pelo menos um ADMIN ativo'))
    renderizar('/usuarios')

    await userEvent.click(await screen.findByRole('button', { name: 'Desativar' }))
    await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Desativar' }))

    expect(usuarios.alterarAtivo).toHaveBeenCalledWith(RECEPCAO.id, false)
    expect(await screen.findByRole('alert')).toHaveTextContent('o painel precisa de pelo menos um ADMIN ativo')
  })

  it('Sair encerra a sessão e volta ao login', async () => {
    logadoComo(ADMIN)
    renderizar('/alunos')

    await userEvent.click(await screen.findByRole('button', { name: 'Sair' }))

    expect(await screen.findByRole('heading', { name: 'Entrar' })).toBeInTheDocument()
    expect(auth.sair).toHaveBeenCalledOnce()
  })

  it('401 numa chamada qualquer volta ao login com o aviso', async () => {
    logadoComo(ADMIN)
    renderizar('/alunos')
    await screen.findByText('Nenhum aluno cadastrado')

    act(() => window.dispatchEvent(new Event(EVENTO_SESSAO_EXPIRADA)))

    expect(await screen.findByText(AVISO_SESSAO_EXPIRADA)).toBeInTheDocument()
  })

  it('painel reaberto depois de 15 min parado (navegador fechado sem Sair) sai na hora', async () => {
    logadoComo(ADMIN)
    localStorage.setItem(CHAVE_ULTIMA_ATIVIDADE, String(Date.now() - LIMITE_DE_INATIVIDADE_MS - 1000))

    renderizar('/alunos')

    expect(await screen.findByText(AVISO_INATIVIDADE)).toBeInTheDocument()
    expect(auth.sair).toHaveBeenCalledOnce()
  })

  it('login novo começa o prazo do zero mesmo com um registro antigo', async () => {
    vi.mocked(auth.estado).mockResolvedValue({ primeiroAcesso: false, usuario: null })
    vi.mocked(auth.entrar).mockResolvedValue(ADMIN)
    localStorage.setItem(CHAVE_ULTIMA_ATIVIDADE, String(Date.now() - LIMITE_DE_INATIVIDADE_MS - 1000))
    renderizar('/login')

    await userEvent.type(await screen.findByLabelText('E-mail'), 'diego@academia.local')
    await userEvent.type(screen.getByLabelText('Senha'), 'Senha12345')
    await userEvent.click(screen.getByRole('button', { name: 'Entrar' }))

    expect(await screen.findByText('Nenhum aluno cadastrado')).toBeInTheDocument()
    expect(auth.sair).not.toHaveBeenCalled()
  })

  it('15 min sem uso chamam o logout e vão para o login; uso antes disso renova o prazo', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    logadoComo(ADMIN)
    renderizar('/alunos')
    await screen.findByText('Nenhum aluno cadastrado')

    await act(async () => {
      vi.advanceTimersByTime(LIMITE_DE_INATIVIDADE_MS - 60_000)
      window.dispatchEvent(new Event('keydown'))
      vi.advanceTimersByTime(LIMITE_DE_INATIVIDADE_MS - 60_000)
    })
    expect(auth.sair).not.toHaveBeenCalled()

    await act(async () => {
      vi.advanceTimersByTime(60_000 + 15_000)
    })

    expect(auth.sair).toHaveBeenCalledOnce()
    expect(await screen.findByText(AVISO_INATIVIDADE)).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Entrar' })).toBeInTheDocument()
  })
})
