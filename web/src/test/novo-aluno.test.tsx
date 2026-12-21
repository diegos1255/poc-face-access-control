import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import * as alunos from '../services/alunos'
import { ADMIN, erroDaApi, logadoComo, MARIA, MARIA_DETALHE, renderizar } from './apoio'

vi.mock('../services/auth')
vi.mock('../services/alunos')

async function preencher() {
  await userEvent.type(await screen.findByLabelText('Nome'), 'Maria Souza')
  await userEvent.type(screen.getByLabelText('CPF'), '52998224725')
  await userEvent.type(screen.getByLabelText('Telefone (opcional)'), '11987654321')
}

describe('REQ-10 Novo aluno', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    logadoComo(ADMIN)
    vi.mocked(alunos.termoVigente).mockResolvedValue({ versao: '2026-12-v1', texto: 'Autorizo o uso da minha biometria facial.' })
  })

  it('mostra o termo vigente e "Salvar" fica desabilitado sem o consentimento', async () => {
    renderizar('/alunos/novo')
    await preencher()

    expect(await screen.findByText('Autorizo o uso da minha biometria facial.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Salvar' })).toBeDisabled()
    await userEvent.click(screen.getByRole('checkbox', { name: 'O aluno leu e autorizou o uso da biometria facial' }))
    expect(screen.getByRole('button', { name: 'Salvar' })).toBeEnabled()
  })

  it('CPF ganha a máscara na digitação e para em 11 dígitos', async () => {
    renderizar('/alunos/novo')

    await userEvent.type(await screen.findByLabelText('CPF'), '5299822')
    expect(screen.getByLabelText('CPF')).toHaveValue('529.982.2')
    await userEvent.type(screen.getByLabelText('CPF'), '47251')
    await userEvent.tab()

    expect(screen.getByLabelText('CPF')).toHaveValue('529.982.247-25')
  })

  it('envia só dígitos, o consentimento e a versão do termo, e abre o detalhe', async () => {
    vi.mocked(alunos.criarAluno).mockResolvedValue(MARIA)
    vi.mocked(alunos.detalharAluno).mockResolvedValue(MARIA_DETALHE)
    renderizar('/alunos/novo')
    await preencher()
    await userEvent.click(screen.getByRole('checkbox'))

    await userEvent.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByRole('heading', { name: 'Maria Souza' })).toBeInTheDocument()
    expect(screen.getByTestId('endereco')).toHaveTextContent(/^\/alunos\/detalhe$/)
    expect(alunos.detalharAluno).toHaveBeenCalledWith(MARIA.id)
    expect(alunos.criarAluno).toHaveBeenCalledWith({
      nome: 'Maria Souza', cpf: '52998224725', telefone: '11987654321', email: null,
      consentimentoBiometria: true, versaoTermo: '2026-12-v1',
    })
    expect(screen.getByText('Aluno cadastrado')).toBeInTheDocument()
  })

  it('409 CPF_JA_CADASTRADO mostra a mensagem da API e os campos continuam preenchidos', async () => {
    vi.mocked(alunos.criarAluno).mockRejectedValue(erroDaApi(409, 'CPF_JA_CADASTRADO', 'já existe um aluno com esse CPF'))
    renderizar('/alunos/novo')
    await preencher()
    await userEvent.click(screen.getByRole('checkbox'))

    await userEvent.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('já existe um aluno com esse CPF')
    expect(screen.getByLabelText('Nome')).toHaveValue('Maria Souza')
    expect(screen.getByLabelText('CPF')).toHaveValue('529.982.247-25')
  })

  it('erro de campo da API aparece no campo', async () => {
    vi.mocked(alunos.criarAluno).mockRejectedValue(
      erroDaApi(400, 'ENTRADA_INVALIDA', 'entrada inválida', [{ field: 'cpf', message: 'CPF inválido' }]))
    renderizar('/alunos/novo')
    await preencher()
    await userEvent.click(screen.getByRole('checkbox'))

    await userEvent.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByText('CPF inválido')).toBeInTheDocument()
    expect(screen.getByLabelText('CPF')).toHaveAttribute('aria-invalid', 'true')
  })
})
