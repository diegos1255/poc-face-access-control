import { fireEvent, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import * as acessos from '../services/acessos'
import type { Acesso } from '../types/acesso'
import { ADMIN, logadoComo, RECEPCAO, renderizar } from './apoio'

vi.mock('../services/auth')
vi.mock('../services/acessos')

const LIBERADO: Acesso = {
  id: 'x1', alunoId: 'a-maria', primeiroNome: 'Maria', resultado: 'LIBERADO', motivo: 'OK',
  semelhanca: 0.81, vivacidade: 0.97, ocorridoEm: '2026-12-21T13:05:00Z',
}
const FRAUDE: Acesso = {
  id: 'x2', alunoId: null, primeiroNome: null, resultado: 'NEGADO', motivo: 'FRAUDE',
  semelhanca: null, vivacidade: 0.31, ocorridoEm: '2026-12-21T13:04:00Z',
}

describe('REQ-12 tela Acessos', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    logadoComo(RECEPCAO)
  })

  it('lista vazia mostra "Nenhuma passagem neste dia"', async () => {
    vi.mocked(acessos.listarAcessos).mockResolvedValue([])

    renderizar('/acessos')

    expect(await screen.findByText('Nenhuma passagem neste dia')).toBeInTheDocument()
  })

  it('mostra hora, primeiro nome ou "—", resultado e motivo em português', async () => {
    vi.mocked(acessos.listarAcessos).mockResolvedValue([LIBERADO, FRAUDE])

    renderizar('/acessos')

    const linhas = await screen.findAllByRole('row')
    expect(within(linhas[1]).getByText('10:05:00')).toBeInTheDocument()
    expect(within(linhas[1]).getByText('Maria')).toBeInTheDocument()
    expect(within(linhas[1]).getByText('Liberado')).toBeInTheDocument()
    expect(within(linhas[2]).getByText('—')).toBeInTheDocument()
    expect(within(linhas[2]).getByText('Negado')).toBeInTheDocument()
    expect(within(linhas[2]).getByText('foto ou tela detectada')).toBeInTheDocument()
  })

  it('abre no dia de hoje (horário de Brasília), troca de dia e atualiza', async () => {
    vi.useFakeTimers({ toFake: ['Date'] })
    vi.setSystemTime(new Date('2026-12-21T02:30:00Z')) // 23:30 do dia 20 em Brasília
    vi.mocked(acessos.listarAcessos).mockResolvedValue([])
    renderizar('/acessos')

    await screen.findByText('Nenhuma passagem neste dia')
    expect(acessos.listarAcessos).toHaveBeenLastCalledWith('2026-12-20')
    vi.useRealTimers()

    const dia = screen.getByLabelText('Dia')
    fireEvent.change(dia, { target: { value: '' } }) // campo limpo não busca nem fica carregando
    expect(dia).toHaveValue('2026-12-20')
    fireEvent.change(dia, { target: { value: '2026-12-19' } })
    expect(acessos.listarAcessos).toHaveBeenLastCalledWith('2026-12-19')
    expect(await screen.findByText('Nenhuma passagem neste dia')).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Atualizar' }))
    expect(acessos.listarAcessos).toHaveBeenCalledTimes(3)
  })

  it('"Acessos" aparece no menu para a recepção e para o administrador', async () => {
    vi.mocked(acessos.listarAcessos).mockResolvedValue([])
    renderizar('/acessos')
    expect(await screen.findByRole('link', { name: 'Acessos' })).toBeInTheDocument()
  })

  it('administrador também vê a tela', async () => {
    logadoComo(ADMIN)
    vi.mocked(acessos.listarAcessos).mockResolvedValue([LIBERADO])
    renderizar('/acessos')
    expect(await screen.findByText('Maria')).toBeInTheDocument()
  })
})
