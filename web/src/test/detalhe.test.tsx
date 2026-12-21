import { act, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import * as alunos from '../services/alunos'
import { RECONHECIMENTO_INDISPONIVEL } from '../utils/apiError'
import { ADMIN, erroDaApi, logadoComo, MARIA, MARIA_DETALHE, renderizar } from './apoio'

vi.mock('../services/auth')
vi.mock('../services/alunos')

/** Promessa que o teste resolve quando quiser (face-service ainda "capturando"). */
function pendente<T>() {
  let resolver!: (valor: T) => void
  const promessa = new Promise<T>((r) => (resolver = r))
  return { promessa, resolver }
}

describe('REQ-10 detalhe do aluno', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    logadoComo(ADMIN)
    vi.mocked(alunos.detalharAluno).mockResolvedValue(MARIA_DETALHE)
  })
  afterEach(() => vi.useRealTimers())

  it('olhinho fechado esconde telefone e e-mail sem chamar /contato; aberto chama uma vez só', async () => {
    vi.mocked(alunos.contatoDoAluno).mockResolvedValue({ telefone: '11987654321', email: 'maria@exemplo.com' })
    renderizar('/alunos/a-maria')

    await screen.findByRole('heading', { name: 'Maria Souza' })
    expect(screen.getAllByText('•••')).toHaveLength(2)
    expect(alunos.contatoDoAluno).not.toHaveBeenCalled()

    await userEvent.click(screen.getByRole('button', { name: 'Mostrar contato' }))
    expect(await screen.findByText('(11) 98765-4321')).toBeInTheDocument()
    expect(screen.getByText('maria@exemplo.com')).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Esconder contato' }))
    await userEvent.click(screen.getByRole('button', { name: 'Mostrar contato' }))
    expect(alunos.contatoDoAluno).toHaveBeenCalledOnce()
  })

  it('cadastrar rosto mostra a contagem de 20 s e, com 201, o toast e o selo "Biometria cadastrada"', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    const resposta = pendente<{ amostras: number }>()
    vi.mocked(alunos.cadastrarRosto).mockReturnValue(resposta.promessa)
    renderizar('/alunos/a-maria')
    await userEvent.click(await screen.findByRole('button', { name: 'Cadastrar rosto' }))

    expect(screen.getByRole('dialog', { name: 'Olhe para a câmera do computador' })).toBeInTheDocument()
    expect(screen.getByLabelText('20 segundos')).toBeInTheDocument()
    await act(async () => {
      vi.advanceTimersByTime(3000)
    })
    expect(screen.getByLabelText('17 segundos')).toBeInTheDocument()

    vi.mocked(alunos.detalharAluno).mockResolvedValue({ ...MARIA_DETALHE, biometria: 'CADASTRADA' })
    await act(async () => resposta.resolver({ amostras: 5 }))

    expect(await screen.findByText('Rosto cadastrado com 5 amostras')).toBeInTheDocument()
    expect(screen.getByText('Biometria cadastrada')).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(alunos.cadastrarRosto).toHaveBeenCalledWith('a-maria', false)
  })

  it('dois cliques seguidos em "Cadastrar rosto" fazem um pedido só', async () => {
    const resposta = pendente<{ amostras: number }>()
    vi.mocked(alunos.cadastrarRosto).mockReturnValue(resposta.promessa)
    renderizar('/alunos/a-maria')
    const botao = await screen.findByRole('button', { name: 'Cadastrar rosto' })

    await userEvent.click(botao)
    await userEvent.click(botao)

    expect(alunos.cadastrarRosto).toHaveBeenCalledOnce()
    await act(async () => resposta.resolver({ amostras: 5 }))
  })

  it('503 do face-service mostra "Serviço de reconhecimento indisponível"', async () => {
    vi.mocked(alunos.cadastrarRosto).mockRejectedValue(
      erroDaApi(503, 'FACE_SERVICE_INDISPONIVEL', 'o serviço de reconhecimento não respondeu'))
    renderizar('/alunos/a-maria')

    await userEvent.click(await screen.findByRole('button', { name: 'Cadastrar rosto' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(RECONHECIMENTO_INDISPONIVEL)
  })

  it('com o rosto já cadastrado, "Cadastrar de novo" pede confirmação e manda substituir=true', async () => {
    vi.mocked(alunos.detalharAluno).mockResolvedValue({ ...MARIA_DETALHE, biometria: 'CADASTRADA' })
    vi.mocked(alunos.cadastrarRosto).mockResolvedValue({ amostras: 5 })
    renderizar('/alunos/a-maria')

    await userEvent.click(await screen.findByRole('button', { name: 'Cadastrar de novo' }))
    expect(alunos.cadastrarRosto).not.toHaveBeenCalled()
    await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Cadastrar de novo' }))

    expect(alunos.cadastrarRosto).toHaveBeenCalledWith('a-maria', true)
  })

  it('aluno inexistente mostra "Aluno não encontrado." com o caminho de volta', async () => {
    vi.mocked(alunos.detalharAluno).mockRejectedValue(erroDaApi(404, 'NAO_ENCONTRADO', 'aluno não encontrado'))

    renderizar('/alunos/nao-existe')

    expect(await screen.findByRole('alert')).toHaveTextContent('Aluno não encontrado.')
    expect(screen.getByRole('link', { name: 'Voltar para Alunos' })).toHaveAttribute('href', '/alunos')
  })

  it('503 da câmera também diz que o reconhecimento está indisponível, com o motivo', async () => {
    vi.mocked(alunos.cadastrarRosto).mockRejectedValue(erroDaApi(503, 'CAMERA_INDISPONIVEL', 'câmera indisponível'))
    renderizar('/alunos/a-maria')

    await userEvent.click(await screen.findByRole('button', { name: 'Cadastrar rosto' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(`${RECONHECIMENTO_INDISPONIVEL}: a câmera do computador não está respondendo.`)
  })

  it('confirmação fecha com Esc sem cadastrar', async () => {
    vi.mocked(alunos.detalharAluno).mockResolvedValue({ ...MARIA_DETALHE, biometria: 'CADASTRADA' })
    renderizar('/alunos/a-maria')
    await userEvent.click(await screen.findByRole('button', { name: 'Cadastrar de novo' }))

    await userEvent.keyboard('{Escape}')

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(alunos.cadastrarRosto).not.toHaveBeenCalled()
  })

  it('telefone do olhinho aparece com máscara', async () => {
    vi.mocked(alunos.contatoDoAluno).mockResolvedValue({ telefone: '11987654321', email: null })
    renderizar('/alunos/a-maria')

    await userEvent.click(await screen.findByRole('button', { name: 'Mostrar contato' }))

    expect(await screen.findByText('(11) 98765-4321')).toBeInTheDocument()
  })

  it('sem consentimento vigente o botão fica desabilitado', async () => {
    vi.mocked(alunos.detalharAluno).mockResolvedValue({
      ...MARIA_DETALHE, consentimento: { ...MARIA_DETALHE.consentimento!, vigente: false, revogadoEm: '2026-12-21T15:00:00Z' },
    })
    renderizar('/alunos/a-maria')

    expect(await screen.findByRole('button', { name: 'Cadastrar rosto' })).toBeDisabled()
    expect(screen.getByText('Revogado em 21/12/2026 12:00')).toBeInTheDocument()
  })

  it('mudar a situação chama a API e atualiza o selo', async () => {
    vi.mocked(alunos.alterarSituacao).mockResolvedValue({ ...MARIA, situacao: 'INADIMPLENTE' })
    renderizar('/alunos/a-maria')

    await userEvent.selectOptions(await screen.findByLabelText('Mudar situação'), 'INADIMPLENTE')

    expect(alunos.alterarSituacao).toHaveBeenCalledWith('a-maria', 'INADIMPLENTE')
    expect(await screen.findByText('Situação alterada para Inadimplente')).toBeInTheDocument()
  })
})
