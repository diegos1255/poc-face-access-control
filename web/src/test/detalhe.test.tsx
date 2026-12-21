import { act, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import * as alunos from '../services/alunos'
import { CHAVE_ALUNO_ABERTO } from '../utils/alunoAberto'
import { RECONHECIMENTO_INDISPONIVEL } from '../utils/apiError'
import { ADMIN, erroDaApi, JOAO_ID, logadoComo, MARIA, MARIA_DETALHE, renderizarDetalhe } from './apoio'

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
    renderizarDetalhe(MARIA.id)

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
    renderizarDetalhe(MARIA.id)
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
    expect(alunos.cadastrarRosto).toHaveBeenCalledWith(MARIA.id, false)
  })

  it('dois cliques seguidos em "Cadastrar rosto" fazem um pedido só', async () => {
    const resposta = pendente<{ amostras: number }>()
    vi.mocked(alunos.cadastrarRosto).mockReturnValue(resposta.promessa)
    renderizarDetalhe(MARIA.id)
    const botao = await screen.findByRole('button', { name: 'Cadastrar rosto' })

    await userEvent.click(botao)
    await userEvent.click(botao)

    expect(alunos.cadastrarRosto).toHaveBeenCalledOnce()
    await act(async () => resposta.resolver({ amostras: 5 }))
  })

  it('503 do face-service mostra "Serviço de reconhecimento indisponível"', async () => {
    vi.mocked(alunos.cadastrarRosto).mockRejectedValue(
      erroDaApi(503, 'FACE_SERVICE_INDISPONIVEL', 'o serviço de reconhecimento não respondeu'))
    renderizarDetalhe(MARIA.id)

    await userEvent.click(await screen.findByRole('button', { name: 'Cadastrar rosto' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(RECONHECIMENTO_INDISPONIVEL)
  })

  it('com o rosto já cadastrado, "Cadastrar de novo" pede confirmação e manda substituir=true', async () => {
    vi.mocked(alunos.detalharAluno).mockResolvedValue({ ...MARIA_DETALHE, biometria: 'CADASTRADA' })
    vi.mocked(alunos.cadastrarRosto).mockResolvedValue({ amostras: 5 })
    renderizarDetalhe(MARIA.id)

    await userEvent.click(await screen.findByRole('button', { name: 'Cadastrar de novo' }))
    expect(alunos.cadastrarRosto).not.toHaveBeenCalled()
    await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Cadastrar de novo' }))

    expect(alunos.cadastrarRosto).toHaveBeenCalledWith(MARIA.id, true)
  })

  it('aluno inexistente (404) apaga a chave e volta para Alunos com o aviso', async () => {
    vi.mocked(alunos.detalharAluno).mockRejectedValue(erroDaApi(404, 'NAO_ENCONTRADO', 'aluno não encontrado'))
    vi.mocked(alunos.listarAlunos).mockResolvedValue({ itens: [], pagina: 0, tamanho: 20, totalItens: 0, totalPaginas: 0 })

    renderizarDetalhe(MARIA.id)

    expect(await screen.findByRole('heading', { name: 'Alunos' })).toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent('Aluno não encontrado.')
    expect(sessionStorage.getItem(CHAVE_ALUNO_ABERTO)).toBeNull()
  })

  it('503 da câmera também diz que o reconhecimento está indisponível, com o motivo', async () => {
    vi.mocked(alunos.cadastrarRosto).mockRejectedValue(erroDaApi(503, 'CAMERA_INDISPONIVEL', 'câmera indisponível'))
    renderizarDetalhe(MARIA.id)

    await userEvent.click(await screen.findByRole('button', { name: 'Cadastrar rosto' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(`${RECONHECIMENTO_INDISPONIVEL}: a câmera do computador não está respondendo.`)
  })

  it('confirmação fecha com Esc sem cadastrar', async () => {
    vi.mocked(alunos.detalharAluno).mockResolvedValue({ ...MARIA_DETALHE, biometria: 'CADASTRADA' })
    renderizarDetalhe(MARIA.id)
    await userEvent.click(await screen.findByRole('button', { name: 'Cadastrar de novo' }))

    await userEvent.keyboard('{Escape}')

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(alunos.cadastrarRosto).not.toHaveBeenCalled()
  })

  it('telefone do olhinho aparece com máscara', async () => {
    vi.mocked(alunos.contatoDoAluno).mockResolvedValue({ telefone: '11987654321', email: null })
    renderizarDetalhe(MARIA.id)

    await userEvent.click(await screen.findByRole('button', { name: 'Mostrar contato' }))

    expect(await screen.findByText('(11) 98765-4321')).toBeInTheDocument()
  })

  it('sem consentimento vigente o botão fica desabilitado', async () => {
    vi.mocked(alunos.detalharAluno).mockResolvedValue({
      ...MARIA_DETALHE, consentimento: { ...MARIA_DETALHE.consentimento!, vigente: false, revogadoEm: '2026-12-21T15:00:00Z' },
    })
    renderizarDetalhe(MARIA.id)

    expect(await screen.findByRole('button', { name: 'Cadastrar rosto' })).toBeDisabled()
    expect(screen.getByText('Revogado em 21/12/2026 12:00')).toBeInTheDocument()
  })

  it('mudar a situação chama a API e atualiza o selo', async () => {
    vi.mocked(alunos.alterarSituacao).mockResolvedValue({ ...MARIA, situacao: 'INADIMPLENTE' })
    renderizarDetalhe(MARIA.id)

    await userEvent.selectOptions(await screen.findByLabelText('Mudar situação'), 'INADIMPLENTE')

    expect(alunos.alterarSituacao).toHaveBeenCalledWith(MARIA.id, 'INADIMPLENTE')
    expect(await screen.findByText('Situação alterada para Inadimplente')).toBeInTheDocument()
  })

  it('rosto de outro aluno: toast e link "Ver o aluno com este rosto" para o outro aluno', async () => {
    vi.mocked(alunos.cadastrarRosto).mockRejectedValue(erroDaApi(409, 'ROSTO_DE_OUTRO_ALUNO',
      'Este rosto já está cadastrado para outro aluno.', [], JOAO_ID))
    vi.mocked(alunos.detalharAluno).mockImplementation(async (id) =>
      id === JOAO_ID ? { ...MARIA_DETALHE, id: JOAO_ID, nome: 'João Lima' } : MARIA_DETALHE)
    renderizarDetalhe(MARIA.id)

    await userEvent.click(await screen.findByRole('button', { name: 'Cadastrar rosto' }))

    expect(await screen.findByText('Este rosto já está cadastrado para outro aluno.')).toBeInTheDocument()
    const link = await screen.findByRole('link', { name: 'Ver o aluno com este rosto' })
    expect(link).toHaveAttribute('href', '/alunos/detalhe')
    expect(screen.queryByText('Excluído')).not.toBeInTheDocument()

    await userEvent.click(link)
    expect(await screen.findByRole('heading', { name: 'João Lima' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Ver o aluno com este rosto' })).not.toBeInTheDocument()
  })

  it('rosto de aluno excluído: o link vem com o selo "Excluído"', async () => {
    vi.mocked(alunos.cadastrarRosto).mockRejectedValue(erroDaApi(409, 'ROSTO_DE_OUTRO_ALUNO',
      'Este rosto já está cadastrado para outro aluno.', [], 'a-ex'))
    vi.mocked(alunos.detalharAluno).mockImplementation(async (id) =>
      id === 'a-ex' ? { ...MARIA_DETALHE, id: 'a-ex', nome: 'EXCLUÍDO', situacao: 'EXCLUIDO' } : MARIA_DETALHE)
    renderizarDetalhe(MARIA.id)

    await userEvent.click(await screen.findByRole('button', { name: 'Cadastrar rosto' }))

    const aviso = await screen.findByTestId('rosto-de-outro')
    expect(within(aviso).getByRole('link', { name: 'Ver o aluno com este rosto' })).toBeInTheDocument()
    expect(within(aviso).getByText('Excluído')).toBeInTheDocument()
  })

  it('sem conseguir buscar o outro aluno: só o link, sem afirmar a situação', async () => {
    vi.mocked(alunos.cadastrarRosto).mockRejectedValue(erroDaApi(409, 'ROSTO_DE_OUTRO_ALUNO',
      'Este rosto já está cadastrado para outro aluno.', [], JOAO_ID))
    vi.mocked(alunos.detalharAluno).mockImplementation(async (id) => {
      if (id === JOAO_ID) throw erroDaApi(500, 'ERRO_INTERNO', 'erro interno')
      return MARIA_DETALHE
    })
    renderizarDetalhe(MARIA.id)

    await userEvent.click(await screen.findByRole('button', { name: 'Cadastrar rosto' }))

    const aviso = await screen.findByTestId('rosto-de-outro')
    expect(within(aviso).getByRole('link', { name: 'Ver o aluno com este rosto' })).toHaveAttribute('href', '/alunos/detalhe')
    expect(within(aviso).queryByText(/Excluído|Ativo/)).not.toBeInTheDocument()
  })

  it('rosto num cadastro que não existe mais: aviso sem link', async () => {
    vi.mocked(alunos.cadastrarRosto).mockRejectedValue(erroDaApi(409, 'ROSTO_DE_OUTRO_ALUNO',
      'Este rosto já está cadastrado para outro aluno.', [], 'a-orfao'))
    vi.mocked(alunos.detalharAluno).mockImplementation(async (id) => {
      if (id === 'a-orfao') throw erroDaApi(404, 'NAO_ENCONTRADO', 'aluno não encontrado')
      return MARIA_DETALHE
    })
    renderizarDetalhe(MARIA.id)

    await userEvent.click(await screen.findByRole('button', { name: 'Cadastrar rosto' }))

    expect(await screen.findByText('Este rosto está num cadastro que não existe mais. Avise o administrador.')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Ver o aluno com este rosto' })).not.toBeInTheDocument()
  })

  it('excluir: confirma, chama o DELETE, avisa "Aluno excluído" e volta para a lista', async () => {
    vi.mocked(alunos.excluirAluno).mockResolvedValue({ pendente: false })
    vi.mocked(alunos.listarAlunos).mockResolvedValue({ itens: [], pagina: 1, tamanho: 20, totalItens: 0, totalPaginas: 0 })
    renderizarDetalhe(MARIA.id)

    await userEvent.click(await screen.findByRole('button', { name: 'Excluir aluno' }))
    const dialogo = screen.getByRole('dialog')
    expect(alunos.excluirAluno).not.toHaveBeenCalled()
    await userEvent.click(within(dialogo).getByRole('button', { name: 'Excluir' }))

    expect(await screen.findByText('Aluno excluído')).toBeInTheDocument()
    expect(alunos.excluirAluno).toHaveBeenCalledWith(MARIA.id)
    expect(await screen.findByRole('heading', { name: 'Alunos' })).toBeInTheDocument()
  })

  it('excluir com o face-service fora (202) avisa que a biometria será apagada depois', async () => {
    vi.mocked(alunos.excluirAluno).mockResolvedValue({ pendente: true })
    vi.mocked(alunos.listarAlunos).mockResolvedValue({ itens: [], pagina: 1, tamanho: 20, totalItens: 0, totalPaginas: 0 })
    renderizarDetalhe(MARIA.id)

    await userEvent.click(await screen.findByRole('button', { name: 'Excluir aluno' }))
    await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Excluir' }))

    expect(await screen.findByText('Exclusão registrada; a biometria será apagada quando o serviço voltar')).toBeInTheDocument()
  })

  it('durante a exclusão o botão fica travado: duplo clique manda um DELETE só', async () => {
    const resposta = pendente<{ pendente: boolean }>()
    vi.mocked(alunos.excluirAluno).mockReturnValue(resposta.promessa)
    vi.mocked(alunos.listarAlunos).mockResolvedValue({ itens: [], pagina: 1, tamanho: 20, totalItens: 0, totalPaginas: 0 })
    renderizarDetalhe(MARIA.id)

    await userEvent.click(await screen.findByRole('button', { name: 'Excluir aluno' }))
    const excluir = within(screen.getByRole('dialog')).getByRole('button', { name: 'Excluir' })
    await userEvent.click(excluir)
    await userEvent.click(excluir)

    expect(alunos.excluirAluno).toHaveBeenCalledTimes(1)
    expect(within(screen.getByRole('dialog')).getByRole('button', { name: /Cancelar/ })).toBeDisabled()
    await act(async () => resposta.resolver({ pendente: false }))
  })

  it('revogar: confirma, chama o DELETE do consentimento e recarrega', async () => {
    vi.mocked(alunos.revogarConsentimento).mockResolvedValue()
    renderizarDetalhe(MARIA.id)

    await userEvent.click(await screen.findByRole('button', { name: 'Revogar consentimento' }))
    vi.mocked(alunos.detalharAluno).mockResolvedValue({
      ...MARIA_DETALHE, consentimento: { ...MARIA_DETALHE.consentimento!, vigente: false, revogadoEm: '2026-12-21T14:00:00Z' },
    })
    await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Revogar' }))

    expect(await screen.findByText('Consentimento revogado; o rosto será apagado do reconhecimento')).toBeInTheDocument()
    expect(alunos.revogarConsentimento).toHaveBeenCalledWith(MARIA.id)
    expect(await screen.findByRole('button', { name: 'Registrar novo consentimento' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Revogar consentimento' })).not.toBeInTheDocument()
  })

  it('novo consentimento depois da revogação usa a versão vigente do termo', async () => {
    vi.mocked(alunos.detalharAluno).mockResolvedValue({
      ...MARIA_DETALHE, consentimento: { ...MARIA_DETALHE.consentimento!, vigente: false, revogadoEm: '2026-12-21T14:00:00Z' },
    })
    vi.mocked(alunos.termoVigente).mockResolvedValue({ versao: '2026-12-v1', texto: 'Texto do termo' })
    vi.mocked(alunos.registrarConsentimento).mockResolvedValue()
    renderizarDetalhe(MARIA.id)

    await userEvent.click(await screen.findByRole('button', { name: 'Registrar novo consentimento' }))
    const dialogo = await screen.findByRole('dialog')
    expect(within(dialogo).getByText('Texto do termo')).toBeInTheDocument()
    await userEvent.click(within(dialogo).getByRole('button', { name: 'Registrar aceite' }))

    expect(await screen.findByText('Consentimento registrado')).toBeInTheDocument()
    expect(alunos.registrarConsentimento).toHaveBeenCalledWith(MARIA.id, '2026-12-v1')
  })

  it('aluno excluído não mostra os botões de excluir e revogar', async () => {
    vi.mocked(alunos.detalharAluno).mockResolvedValue({
      ...MARIA_DETALHE, nome: 'EXCLUÍDO', cpfMascarado: null, situacao: 'EXCLUIDO',
      consentimento: { ...MARIA_DETALHE.consentimento!, vigente: false, revogadoEm: '2026-12-21T14:00:00Z' },
    })
    renderizarDetalhe(MARIA.id)

    await screen.findByRole('heading', { name: 'EXCLUÍDO' })
    expect(screen.queryByRole('button', { name: 'Excluir aluno' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Revogar consentimento' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Registrar novo consentimento' })).not.toBeInTheDocument()
  })
})
