import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import * as alunos from '../services/alunos'
import { ADMIN, erroDaApi, logadoComo, MARIA, MARIA_DETALHE, renderizar } from './apoio'

vi.mock('../services/auth')
vi.mock('../services/alunos')

const VAZIA = { itens: [], pagina: 0, tamanho: 20, totalItens: 0, totalPaginas: 0 }

describe('REQ-10 tela Alunos', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    logadoComo(ADMIN)
  })

  it('lista nome, CPF mascarado, situação, biometria e data de cadastro', async () => {
    vi.mocked(alunos.listarAlunos).mockResolvedValue({ ...VAZIA, itens: [MARIA], totalItens: 1, totalPaginas: 1 })

    renderizar('/alunos')

    expect(await screen.findByText('Maria Souza')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Maria Souza' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Editar Maria Souza' })).toHaveTextContent('Editar')
    expect(screen.getByText('***.982.247-**')).toBeInTheDocument()
    expect(screen.getByText('Ativo')).toBeInTheDocument()
    expect(screen.getByText('Biometria pendente')).toBeInTheDocument()
    expect(screen.getByText('21/12/2026 10:05')).toBeInTheDocument()
  })

  it('sem alunos mostra "Nenhum aluno cadastrado"', async () => {
    vi.mocked(alunos.listarAlunos).mockResolvedValue(VAZIA)

    renderizar('/alunos')

    expect(await screen.findByText('Nenhum aluno cadastrado')).toBeInTheDocument()
  })

  it('busca por nome pede a primeira página com o nome', async () => {
    vi.mocked(alunos.listarAlunos).mockResolvedValue(VAZIA)
    renderizar('/alunos')
    await screen.findByText('Nenhum aluno cadastrado')

    await userEvent.type(screen.getByLabelText('Buscar por nome'), ' mar ')
    await userEvent.click(screen.getByRole('button', { name: 'Buscar' }))

    expect(alunos.listarAlunos).toHaveBeenLastCalledWith('mar', 0)
  })

  it('repetir a mesma busca recarrega a lista e não fica carregando', async () => {
    vi.mocked(alunos.listarAlunos).mockResolvedValue(VAZIA)
    renderizar('/alunos')
    await screen.findByText('Nenhum aluno cadastrado')

    await userEvent.click(screen.getByRole('button', { name: 'Buscar' }))

    expect(await screen.findByText('Nenhum aluno cadastrado')).toBeInTheDocument()
    expect(alunos.listarAlunos).toHaveBeenCalledTimes(2)
  })

  it('access-api fora do ar atrás do nginx (502) diz para conferir o docker compose', async () => {
    const erro = erroDaApi(502, '', '')
    erro.response!.data = '<html>502 Bad Gateway</html>' as never // página do nginx, não o JSON da API
    vi.mocked(alunos.listarAlunos).mockRejectedValue(erro)

    renderizar('/alunos')

    expect(await screen.findByRole('alert')).toHaveTextContent('Confira se o docker compose está no ar.')
  })

  it('busca por CPF manda só os dígitos no corpo e abre o detalhe', async () => {
    vi.mocked(alunos.listarAlunos).mockResolvedValue(VAZIA)
    vi.mocked(alunos.buscarPorCpf).mockResolvedValue(MARIA)
    vi.mocked(alunos.detalharAluno).mockResolvedValue(MARIA_DETALHE)
    renderizar('/alunos')

    await userEvent.type(await screen.findByLabelText('Buscar por CPF'), '52998224725')
    expect(screen.getByLabelText('Buscar por CPF')).toHaveValue('529.982.247-25')
    await userEvent.click(screen.getByRole('button', { name: 'Abrir' }))

    expect(await screen.findByRole('heading', { name: 'Maria Souza' })).toBeInTheDocument()
    expect(screen.getByTestId('endereco')).toHaveTextContent(/^\/alunos\/detalhe$/)
    expect(alunos.detalharAluno).toHaveBeenCalledWith(MARIA.id)
    expect(alunos.buscarPorCpf).toHaveBeenCalledWith('52998224725')
  })

  it('CPF sem aluno avisa "Nenhum aluno com esse CPF."', async () => {
    vi.mocked(alunos.listarAlunos).mockResolvedValue(VAZIA)
    vi.mocked(alunos.buscarPorCpf).mockRejectedValue(erroDaApi(404, 'NAO_ENCONTRADO', 'aluno não encontrado'))
    renderizar('/alunos')

    await userEvent.type(await screen.findByLabelText('Buscar por CPF'), '11144477735')
    await userEvent.click(screen.getByRole('button', { name: 'Abrir' }))

    expect(await screen.findByRole('status')).toHaveTextContent('Nenhum aluno com esse CPF.')
  })
})
