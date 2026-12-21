import { isAxiosError } from 'axios'
import { useCallback, useEffect, useState } from 'react'
import { Link, Navigate, useLocation, useNavigate } from 'react-router'
import { ModalDoRosto } from '../components/ModalDoRosto'
import { BadgeBiometria, BadgeSituacao } from '../components/ui/BadgeSituacao'
import { Button } from '../components/ui/Button'
import { Card } from '../components/ui/Card'
import { ConfirmModal } from '../components/ui/ConfirmModal'
import { Modal } from '../components/ui/Modal'
import { OlhinhoToggle } from '../components/ui/OlhinhoToggle'
import { PageHeader } from '../components/ui/PageHeader'
import { Select } from '../components/ui/Select'
import { useEstadoDoAluno } from '../hooks/useAbrirAluno'
import { useAuth, useToast } from '../hooks/useContextos'
import {
  alterarSituacao, cadastrarRosto, contatoDoAluno, detalharAluno, excluirAluno, registrarConsentimento,
  revogarConsentimento, termoVigente,
} from '../services/alunos'
import type { AlunoDetalhe, Contato, SituacaoAluno, Termo } from '../types/aluno'
import { alunoAbertoAtual, esquecerAlunoAberto, guardarAlunoAberto } from '../utils/alunoAberto'
import { extractApiError, RECONHECIMENTO_INDISPONIVEL } from '../utils/apiError'
import { formatDate, mascararTelefone, TEXTO_DA_SITUACAO } from '../utils/format'
import { TELAS } from '../utils/menus'

const ESCONDIDO = '•••'
const SITUACOES: SituacaoAluno[] = ['ATIVO', 'INADIMPLENTE', 'INATIVO']

/** Todo 503 no cadastro é o reconhecimento fora; a câmera parada ganha o motivo junto. */
function mensagemDoCadastro(e: unknown) {
  const { mensagem, codigo } = extractApiError(e)
  if (codigo === 'CAMERA_INDISPONIVEL') return `${RECONHECIMENTO_INDISPONIVEL}: a câmera do computador não está respondendo.`
  if (isAxiosError(e) && e.response?.status === 503) return RECONHECIMENTO_INDISPONIVEL
  return mensagem
}

function Dado({ rotulo, children }: { rotulo: string; children: React.ReactNode }) {
  return (
    <div>
      <dt className="text-xs text-zinc-500">{rotulo}</dt>
      <dd className="mt-0.5 text-sm font-medium text-zinc-900">{children}</dd>
    </div>
  )
}

/** Outro aluno que já tem este rosto (REQ-16): link, com o selo se excluído; ou o aviso do vetor órfão. */
type RostoDeOutro = { id: string; situacao: SituacaoAluno | null } | { orfao: true }

const ORFAO = 'Este rosto está num cadastro que não existe mais. Avise o administrador.'

function AvisoRostoDeOutro({ outro }: { outro: RostoDeOutro }) {
  const estado = useEstadoDoAluno()
  return (
    <div data-testid="rosto-de-outro" role="status" className="mt-3 rounded-lg bg-amber-50 px-3 py-2 text-sm text-amber-800">
      {'orfao' in outro ? ORFAO : (
        <span className="flex flex-wrap items-center gap-2">
          {/* mesma URL: sem o replace={false}, o Link troca a entrada e o "voltar" pularia o aluno anterior */}
          <Link to={TELAS.detalheAluno} state={estado(outro.id)} replace={false} className="font-semibold text-purple-800 hover:underline">Ver o aluno com este rosto</Link>
          {outro.situacao === 'EXCLUIDO' && <BadgeSituacao situacao="EXCLUIDO" />}
        </span>
      )}
    </div>
  )
}

/**
 * O aluno vem do estado da navegação ou, no F5, da chave do sessionStorage, sempre da sessão atual (REQ-18). Uma
 * instância por aluno: ao seguir o link para outro aluno, a tela começa do zero.
 */
export default function DetalheAlunoDaRota() {
  const { state } = useLocation()
  const { sessao } = useAuth()
  const id = alunoAbertoAtual(state, sessao)

  useEffect(() => {
    if (id && sessao) guardarAlunoAberto({ alunoId: id, sessao })
    else esquecerAlunoAberto()
  }, [id, sessao])

  if (!id) return <Navigate to="/alunos" replace />
  return <DetalheAluno key={id} id={id} />
}

/** Detalhe do aluno (REQ-10, REQ-13 e REQ-16): dados com o olhinho, situação, rosto, consentimento e exclusão. */
function DetalheAluno({ id }: { id: string }) {
  const { mostrar } = useToast()
  const [aluno, setAluno] = useState<AlunoDetalhe | null>(null)
  const [contato, setContato] = useState<Contato | null>(null)
  const [contatoVisivel, setContatoVisivel] = useState(false)
  const [buscandoContato, setBuscandoContato] = useState(false)
  const [mudandoSituacao, setMudandoSituacao] = useState(false)
  const [cadastrando, setCadastrando] = useState(false)
  const [confirmarDeNovo, setConfirmarDeNovo] = useState(false)
  const [erro, setErro] = useState<string | null>(null)
  const [confirmar, setConfirmar] = useState<'excluir' | 'revogar' | null>(null)
  const [termo, setTermo] = useState<Termo | null>(null)
  const [enviando, setEnviando] = useState(false)
  const [rostoDeOutro, setRostoDeOutro] = useState<RostoDeOutro | null>(null)
  const navegar = useNavigate()

  const carregar = useCallback(() => detalharAluno(id).then(setAluno), [id])

  useEffect(() => {
    let ativo = true
    detalharAluno(id)
      .then((a) => ativo && setAluno(a))
      .catch((e) => {
        if (!ativo) return
        const naoExiste = isAxiosError(e) && [400, 404].includes(e.response?.status ?? 0)
        if (!naoExiste) {
          setErro(extractApiError(e).mensagem)
          return
        }
        esquecerAlunoAberto()
        mostrar('Aluno não encontrado.', 'info')
        void navegar('/alunos', { replace: true })
      })
    return () => {
      ativo = false
    }
  }, [id, mostrar, navegar])

  /** Telefone e e-mail só são buscados ao abrir o olhinho, e uma vez só (RT-10). */
  async function alternarContato() {
    if (contatoVisivel) {
      setContatoVisivel(false)
      return
    }
    if (!contato) {
      setBuscandoContato(true)
      try {
        setContato(await contatoDoAluno(id))
      } catch (erro) {
        mostrar(extractApiError(erro).mensagem)
        return
      } finally {
        setBuscandoContato(false)
      }
    }
    setContatoVisivel(true)
  }

  async function mudarSituacao(situacao: SituacaoAluno) {
    setMudandoSituacao(true)
    try {
      const atualizado = await alterarSituacao(id, situacao)
      setAluno((a) => (a ? { ...a, situacao: atualizado.situacao } : a))
      mostrar(`Situação alterada para ${TEXTO_DA_SITUACAO[atualizado.situacao]}`, 'sucesso')
    } catch (erro) {
      mostrar(extractApiError(erro).mensagem)
    } finally {
      setMudandoSituacao(false)
    }
  }

  async function cadastrar(substituir: boolean) {
    if (cadastrando) return
    setRostoDeOutro(null)
    setConfirmarDeNovo(false)
    setCadastrando(true)
    try {
      const { amostras } = await cadastrarRosto(id, substituir)
      mostrar(`Rosto cadastrado com ${amostras} amostras`, 'sucesso')
    } catch (e) {
      mostrar(mensagemDoCadastro(e))
      const { codigo, outroAlunoId } = extractApiError(e)
      if (codigo === 'ROSTO_DE_OUTRO_ALUNO' && outroAlunoId) await mostrarRostoDeOutro(outroAlunoId)
    } finally {
      setCadastrando(false)
    }
    // o selo vem do servidor nos dois casos (no timeout ele volta a pendente)
    await carregar().catch(() => mostrar('Não foi possível atualizar a tela; recarregue a página.'))
  }

  async function mostrarRostoDeOutro(outroId: string) {
    try {
      const outro = await detalharAluno(outroId)
      setRostoDeOutro({ id: outro.id, situacao: outro.situacao })
    } catch (e) {
      const naoExiste = isAxiosError(e) && [400, 404].includes(e.response?.status ?? 0)
      // sem o outro aluno à vista, o link ainda leva à tela dele (que explica o erro)
      setRostoDeOutro(naoExiste ? { orfao: true } : { id: outroId, situacao: null })
    }
  }

  async function excluir() {
    if (enviando) return
    setEnviando(true)
    try {
      const { pendente } = await excluirAluno(id)
      mostrar(pendente ? 'Exclusão registrada; a biometria será apagada quando o serviço voltar' : 'Aluno excluído',
        pendente ? 'info' : 'sucesso')
      navegar('/alunos')
    } catch (e) {
      mostrar(extractApiError(e).mensagem)
    } finally {
      setEnviando(false)
      setConfirmar(null)
    }
  }

  async function revogar() {
    if (enviando) return
    setEnviando(true)
    try {
      await revogarConsentimento(id)
      mostrar('Consentimento revogado; o rosto será apagado do reconhecimento', 'sucesso')
    } catch (e) {
      mostrar(extractApiError(e).mensagem)
    } finally {
      setEnviando(false)
      setConfirmar(null)
    }
    await carregar().catch(() => mostrar('Não foi possível atualizar a tela; recarregue a página.'))
  }

  async function abrirNovoConsentimento() {
    try {
      setTermo(await termoVigente())
    } catch (e) {
      mostrar(extractApiError(e).mensagem)
    }
  }

  async function registrarAceite() {
    if (!termo) return
    setEnviando(true)
    try {
      await registrarConsentimento(id, termo.versao)
      mostrar('Consentimento registrado', 'sucesso')
      setTermo(null)
    } catch (e) {
      mostrar(extractApiError(e).mensagem)
    } finally {
      setEnviando(false)
    }
    await carregar().catch(() => mostrar('Não foi possível atualizar a tela; recarregue a página.'))
  }

  if (erro) {
    return (
      <div role="alert" className="rounded-2xl border border-zinc-100 bg-white p-6 shadow-sm">
        <p className="text-sm text-zinc-700">{erro}</p>
        <Link to="/alunos" className="mt-4 inline-block text-sm font-semibold text-purple-800 hover:underline">Voltar para Alunos</Link>
      </div>
    )
  }
  if (!aluno) return <p className="text-sm text-zinc-500">Carregando…</p>

  const consentimento = aluno.consentimento
  const semConsentimento = !consentimento?.vigente
  const excluido = aluno.situacao === 'EXCLUIDO'
  const jaCadastrada = aluno.biometria === 'CADASTRADA'

  return (
    <>
      <PageHeader titulo={aluno.nome} descricao={`CPF ${aluno.cpfMascarado ?? '—'}`}
        acoes={<Link to="/alunos" className="rounded-xl border border-purple-200 bg-white px-4 py-2.5 text-sm font-semibold text-purple-800 hover:bg-purple-50">Voltar</Link>} />
      <div className="grid gap-6 md:grid-cols-2 md:items-start">
        <Card titulo="Dados do aluno">
          <dl className="grid gap-4">
            <Dado rotulo="Situação"><BadgeSituacao situacao={aluno.situacao} /></Dado>
            <div className="flex items-start justify-between gap-4">
              <div className="grid gap-4">
                <Dado rotulo="Telefone">{contatoVisivel ? (contato?.telefone ? mascararTelefone(contato.telefone) : '—') : ESCONDIDO}</Dado>
                <Dado rotulo="E-mail">{contatoVisivel ? (contato?.email ?? '—') : ESCONDIDO}</Dado>
              </div>
              <OlhinhoToggle visivel={contatoVisivel} aoAlternar={() => void alternarContato()} carregando={buscandoContato} />
            </div>
            <Dado rotulo="Consentimento da biometria">
              {consentimento
                ? (consentimento.vigente
                  ? `Termo ${consentimento.versaoTermo}, aceito em ${formatDate(consentimento.aceitoEm)}`
                  : `Revogado em ${formatDate(consentimento.revogadoEm)}`)
                : 'Sem consentimento'}
            </Dado>
          </dl>
          {!excluido && (
            <div className="mt-4 flex flex-wrap gap-2">
              {consentimento?.vigente
                ? <Button variante="secundario" onClick={() => setConfirmar('revogar')}>Revogar consentimento</Button>
                : <Button variante="secundario" onClick={() => void abrirNovoConsentimento()}>Registrar novo consentimento</Button>}
              <Button variante="perigo" onClick={() => setConfirmar('excluir')}>Excluir aluno</Button>
            </div>
          )}
          {!excluido && (
            <div className="mt-6 border-t border-zinc-100 pt-4">
              <Select rotulo="Mudar situação" value={aluno.situacao} disabled={mudandoSituacao}
                opcoes={SITUACOES.map((s) => ({ valor: s, texto: TEXTO_DA_SITUACAO[s] }))}
                onChange={(e) => void mudarSituacao(e.target.value as SituacaoAluno)} />
            </div>
          )}
        </Card>
        <Card titulo="Rosto para a catraca">
          <BadgeBiometria biometria={aluno.biometria} />
          <p className="mt-3 text-sm text-zinc-600">
            {jaCadastrada
              ? 'O rosto já está cadastrado. Cadastre de novo se a catraca estiver errando.'
              : 'Com o face-service rodando, a janela da catraca captura 5 amostras do rosto.'}
          </p>
          {semConsentimento && !excluido && (
            <p role="status" className="mt-3 rounded-lg bg-amber-50 px-3 py-2 text-sm text-amber-800">Sem consentimento vigente: o rosto não pode ser cadastrado.</p>
          )}
          {rostoDeOutro && <AvisoRostoDeOutro outro={rostoDeOutro} />}
          <div className="mt-6">
            <Button carregando={cadastrando} disabled={semConsentimento || excluido}
              onClick={() => (jaCadastrada ? setConfirmarDeNovo(true) : void cadastrar(false))}>
              {jaCadastrada ? 'Cadastrar de novo' : 'Cadastrar rosto'}
            </Button>
          </div>
        </Card>
      </div>
      {confirmarDeNovo && (
        <ConfirmModal titulo="Cadastrar o rosto de novo?" mensagem="As amostras atuais serão trocadas pelas novas."
          confirmar="Cadastrar de novo" aoConfirmar={() => void cadastrar(true)} aoCancelar={() => setConfirmarDeNovo(false)} />
      )}
      {confirmar === 'excluir' && (
        <ConfirmModal titulo="Excluir o aluno?"
          mensagem="Nome, CPF, telefone, e-mail e o rosto serão apagados. O histórico de passagens fica só com o código do aluno. Não dá para desfazer."
          confirmar="Excluir" carregando={enviando} aoConfirmar={() => void excluir()} aoCancelar={() => setConfirmar(null)} />
      )}
      {confirmar === 'revogar' && (
        <ConfirmModal titulo="Revogar o consentimento?"
          mensagem="O rosto do aluno será apagado e a catraca deixa de reconhecê-lo até um novo aceite e um novo cadastro do rosto."
          confirmar="Revogar" carregando={enviando} aoConfirmar={() => void revogar()} aoCancelar={() => setConfirmar(null)} />
      )}
      {termo && (
        <Modal titulo={`Termo de consentimento ${termo.versao}`} aoFechar={() => setTermo(null)}>
          <div className="max-h-72 overflow-y-auto whitespace-pre-line rounded-lg bg-purple-50/60 p-4 text-sm text-zinc-700">{termo.texto}</div>
          <p className="mt-3 text-sm text-zinc-600">Registre só se o aluno leu o termo e autorizou de novo o uso da biometria facial.</p>
          <div className="mt-6 flex justify-end gap-2">
            <Button variante="secundario" onClick={() => setTermo(null)}>Cancelar</Button>
            <Button carregando={enviando} onClick={() => void registrarAceite()}>Registrar aceite</Button>
          </div>
        </Modal>
      )}
      {cadastrando && <ModalDoRosto />}
    </>
  )
}
