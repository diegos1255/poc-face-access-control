import { act, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import * as alunos from '../services/alunos'
import { EVENTO_SESSAO_EXPIRADA } from '../services/api'
import * as auth from '../services/auth'
import { CHAVE_ALUNO_ABERTO } from '../utils/alunoAberto'
import { TELAS } from '../utils/menus'
import { CHAVE_SESSAO } from '../utils/sessaoDaAba'
import { ADMIN, guardarSessao, JOAO_ID, logadoComo, MARIA, MARIA_DETALHE, RECEPCAO, renderizar, renderizarDetalhe, SESSAO, erroDaApi } from './apoio'

vi.mock('../services/auth')
vi.mock('../services/alunos')

const VAZIA = { itens: [], pagina: 0, tamanho: 20, totalItens: 0, totalPaginas: 0 }
const JOAO = { ...MARIA_DETALHE, id: JOAO_ID, nome: 'João Lima' }

function endereco() {
  return screen.getByTestId('endereco').textContent
}

describe('REQ-18 nenhum id na URL do painel', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    logadoComo(ADMIN)
    vi.mocked(alunos.listarAlunos).mockResolvedValue({ ...VAZIA, itens: [MARIA], totalItens: 1, totalPaginas: 1 })
    vi.mocked(alunos.detalharAluno).mockImplementation(async (id) => (id === JOAO_ID ? JOAO : MARIA_DETALHE))
  })

  it('"Editar" na linha da Maria abre o detalhe dela em /alunos/detalhe, sem id, e guarda a chave', async () => {
    renderizar('/alunos')

    await userEvent.click(await screen.findByRole('button', { name: 'Editar Maria Souza' }))

    expect(await screen.findByRole('heading', { name: 'Maria Souza' })).toBeInTheDocument()
    expect(endereco()).toBe('/alunos/detalhe')
    expect(alunos.detalharAluno).toHaveBeenCalledWith(MARIA.id)
    expect(JSON.parse(sessionStorage.getItem(CHAVE_ALUNO_ABERTO)!).alunoId).toBe(MARIA.id)
  })

  it('recarregar a página (F5) continua no detalhe da Maria', async () => {
    renderizarDetalhe(MARIA.id)

    expect(await screen.findByRole('heading', { name: 'Maria Souza' })).toBeInTheDocument()
    expect(endereco()).toBe('/alunos/detalhe')
  })

  it('/alunos/detalhe numa aba nova, sem aluno escolhido, volta para /alunos', async () => {
    renderizar('/alunos/detalhe')

    expect(await screen.findByRole('heading', { name: 'Alunos' })).toBeInTheDocument()
    expect(endereco()).toBe('/alunos')
    expect(alunos.detalharAluno).not.toHaveBeenCalled()
  })

  it('chave com valor que não é UUID é apagada e volta para /alunos', async () => {
    guardarSessao()
    sessionStorage.setItem(CHAVE_ALUNO_ABERTO, JSON.stringify({ alunoId: 'abc', sessao: SESSAO }))
    renderizar('/alunos/detalhe')

    expect(await screen.findByRole('heading', { name: 'Alunos' })).toBeInTheDocument()
    expect(sessionStorage.getItem(CHAVE_ALUNO_ABERTO)).toBeNull()
    expect(alunos.detalharAluno).not.toHaveBeenCalled()
  })

  it('F5 com o cookie agora de outro usuário (saiu e entrou em outra aba): o aluno aberto é esquecido', async () => {
    guardarSessao(RECEPCAO.id)
    sessionStorage.setItem(CHAVE_ALUNO_ABERTO, JSON.stringify({ alunoId: MARIA.id, sessao: SESSAO }))
    renderizar('/alunos/detalhe')

    expect(await screen.findByRole('heading', { name: 'Alunos' })).toBeInTheDocument()
    expect(alunos.detalharAluno).not.toHaveBeenCalled()
    expect(sessionStorage.getItem(CHAVE_ALUNO_ABERTO)).toBeNull()
  })

  it('chave quebrada (não é JSON) também volta para /alunos', async () => {
    sessionStorage.setItem(CHAVE_ALUNO_ABERTO, 'abc')
    renderizar('/alunos/detalhe')

    expect(await screen.findByRole('heading', { name: 'Alunos' })).toBeInTheDocument()
    expect(sessionStorage.getItem(CHAVE_ALUNO_ABERTO)).toBeNull()
  })

  it('400 do id apaga a chave e volta para /alunos', async () => {
    vi.mocked(alunos.detalharAluno).mockRejectedValue(erroDaApi(400, 'PARAMETRO_INVALIDO', 'id inválido'))
    renderizarDetalhe(MARIA.id)

    expect(await screen.findByRole('heading', { name: 'Alunos' })).toBeInTheDocument()
    expect(sessionStorage.getItem(CHAVE_ALUNO_ABERTO)).toBeNull()
  })

  it('Sair apaga a chave: entrando de novo, /alunos/detalhe volta para /alunos', async () => {
    renderizarDetalhe(MARIA.id)
    await screen.findByRole('heading', { name: 'Maria Souza' })

    await userEvent.click(screen.getByRole('button', { name: 'Sair' }))
    expect(await screen.findByRole('heading', { name: 'Entrar' })).toBeInTheDocument()
    expect(sessionStorage.getItem(CHAVE_ALUNO_ABERTO)).toBeNull()

    vi.mocked(auth.entrar).mockResolvedValue(ADMIN)
    await userEvent.type(screen.getByLabelText('E-mail'), 'diego@academia.local')
    await userEvent.type(screen.getByLabelText('Senha'), 'Senha12345')
    await userEvent.click(screen.getByRole('button', { name: 'Entrar' }))
    expect(await screen.findByRole('heading', { name: 'Alunos' })).toBeInTheDocument()
    await userEvent.click(screen.getByTestId('voltar-no-navegador')) // volta até /alunos/detalhe

    expect(await screen.findByRole('heading', { name: 'Alunos' })).toBeInTheDocument()
    expect(alunos.detalharAluno).toHaveBeenCalledTimes(1)
  })

  it('cada linha da lista tem o seu "Editar"', async () => {
    vi.mocked(alunos.listarAlunos).mockResolvedValue({ ...VAZIA, itens: [MARIA, { ...MARIA, id: JOAO_ID, nome: 'João Lima' }],
      totalItens: 2, totalPaginas: 1 })
    renderizar('/alunos')

    expect(await screen.findByRole('button', { name: 'Editar Maria Souza' })).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Editar João Lima' }))

    expect(await screen.findByRole('heading', { name: 'João Lima' })).toBeInTheDocument()
    expect(alunos.detalharAluno).toHaveBeenCalledWith(JOAO_ID)
  })

  it('nenhuma rota do painel leva parâmetro (id) na URL', () => {
    const app = (import.meta.glob('../App.tsx', { query: '?raw', import: 'default', eager: true }) as Record<string, string>)['../App.tsx']

    expect(Object.values(TELAS).filter((rota) => rota.includes(':'))).toEqual([])
    expect(app).toContain('TELAS.detalheAluno')
    expect(app.match(/path=\S*:/g)).toBeNull()
  })

  it('401 apaga a chave', async () => {
    renderizarDetalhe(MARIA.id)
    await screen.findByRole('heading', { name: 'Maria Souza' })

    act(() => window.dispatchEvent(new Event(EVENTO_SESSAO_EXPIRADA)))

    expect(await screen.findByRole('heading', { name: 'Entrar' })).toBeInTheDocument()
    expect(sessionStorage.getItem(CHAVE_ALUNO_ABERTO)).toBeNull()
  })

  it('o login apaga a chave e começa uma sessão nova', async () => {
    guardarSessao()
    sessionStorage.setItem(CHAVE_ALUNO_ABERTO, JSON.stringify({ alunoId: MARIA.id, sessao: SESSAO }))
    vi.mocked(auth.estado).mockResolvedValue({ primeiroAcesso: false, usuario: null })
    vi.mocked(auth.entrar).mockResolvedValue(RECEPCAO)
    renderizar('/login')

    await userEvent.type(await screen.findByLabelText('E-mail'), 'ana@academia.local')
    await userEvent.type(screen.getByLabelText('Senha'), 'Recepcao123')
    await userEvent.click(screen.getByRole('button', { name: 'Entrar' }))

    expect(await screen.findByRole('heading', { name: 'Alunos' })).toBeInTheDocument()
    expect(sessionStorage.getItem(CHAVE_ALUNO_ABERTO)).toBeNull()
    expect(JSON.parse(sessionStorage.getItem(CHAVE_SESSAO)!)).toEqual({ usuarioId: RECEPCAO.id, sessao: expect.not.stringMatching(SESSAO) })
  })

  it('estado da navegação de outra sessão (voltar no navegador depois de trocar de usuário) volta para /alunos', async () => {
    guardarSessao()
    renderizar({ pathname: '/alunos/detalhe', state: { alunoId: MARIA.id, sessao: 'sessao-antiga' } })

    expect(await screen.findByRole('heading', { name: 'Alunos' })).toBeInTheDocument()
    expect(alunos.detalharAluno).not.toHaveBeenCalled()
  })

  it('o estado da navegação vale sobre a chave e regrava a chave (João por cima da Maria)', async () => {
    guardarSessao()
    sessionStorage.setItem(CHAVE_ALUNO_ABERTO, JSON.stringify({ alunoId: MARIA.id, sessao: SESSAO }))
    renderizar({ pathname: '/alunos/detalhe', state: { alunoId: JOAO_ID, sessao: SESSAO } })

    expect(await screen.findByRole('heading', { name: 'João Lima' })).toBeInTheDocument()
    expect(JSON.parse(sessionStorage.getItem(CHAVE_ALUNO_ABERTO)!)).toEqual({ alunoId: JOAO_ID, sessao: SESSAO })
  })

  it('João aberto e depois Maria: voltar no navegador mostra o João', async () => {
    vi.mocked(alunos.cadastrarRosto).mockRejectedValue(erroDaApi(409, 'ROSTO_DE_OUTRO_ALUNO',
      'Este rosto já está cadastrado para outro aluno.', [], MARIA.id))
    guardarSessao()
    renderizar({ pathname: '/alunos/detalhe', state: { alunoId: JOAO_ID, sessao: SESSAO } })
    await userEvent.click(await screen.findByRole('button', { name: 'Cadastrar rosto' }))
    await userEvent.click(await screen.findByRole('link', { name: 'Ver o aluno com este rosto' }))
    expect(await screen.findByRole('heading', { name: 'Maria Souza' })).toBeInTheDocument()
    expect(endereco()).toBe('/alunos/detalhe')

    await userEvent.click(screen.getByTestId('voltar-no-navegador'))

    expect(await screen.findByRole('heading', { name: 'João Lima' })).toBeInTheDocument()
    expect(JSON.parse(sessionStorage.getItem(CHAVE_ALUNO_ABERTO)!).alunoId).toBe(JOAO_ID)
  })
})
