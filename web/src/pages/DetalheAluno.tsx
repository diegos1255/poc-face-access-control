import { isAxiosError } from 'axios'
import { useCallback, useEffect, useState } from 'react'
import { Link, useParams } from 'react-router'
import { ModalDoRosto } from '../components/ModalDoRosto'
import { BadgeBiometria, BadgeSituacao } from '../components/ui/BadgeSituacao'
import { Button } from '../components/ui/Button'
import { Card } from '../components/ui/Card'
import { ConfirmModal } from '../components/ui/ConfirmModal'
import { OlhinhoToggle } from '../components/ui/OlhinhoToggle'
import { PageHeader } from '../components/ui/PageHeader'
import { Select } from '../components/ui/Select'
import { useToast } from '../hooks/useContextos'
import { alterarSituacao, cadastrarRosto, contatoDoAluno, detalharAluno } from '../services/alunos'
import type { AlunoDetalhe, Contato, SituacaoAluno } from '../types/aluno'
import { extractApiError, RECONHECIMENTO_INDISPONIVEL } from '../utils/apiError'
import { formatDate, mascararTelefone, TEXTO_DA_SITUACAO } from '../utils/format'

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

/** Detalhe do aluno (REQ-10): dados com o olhinho, situação e cadastro do rosto. */
export default function DetalheAluno() {
  const { id = '' } = useParams()
  const { mostrar } = useToast()
  const [aluno, setAluno] = useState<AlunoDetalhe | null>(null)
  const [contato, setContato] = useState<Contato | null>(null)
  const [contatoVisivel, setContatoVisivel] = useState(false)
  const [buscandoContato, setBuscandoContato] = useState(false)
  const [mudandoSituacao, setMudandoSituacao] = useState(false)
  const [cadastrando, setCadastrando] = useState(false)
  const [confirmarDeNovo, setConfirmarDeNovo] = useState(false)
  const [erro, setErro] = useState<string | null>(null)

  const carregar = useCallback(() => detalharAluno(id).then(setAluno), [id])

  useEffect(() => {
    let ativo = true
    detalharAluno(id)
      .then((a) => ativo && setAluno(a))
      .catch((e) => {
        if (!ativo) return
        const naoExiste = isAxiosError(e) && [400, 404].includes(e.response?.status ?? 0)
        setErro(naoExiste ? 'Aluno não encontrado.' : extractApiError(e).mensagem)
      })
    return () => {
      ativo = false
    }
  }, [id])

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
    setConfirmarDeNovo(false)
    setCadastrando(true)
    try {
      const { amostras } = await cadastrarRosto(id, substituir)
      mostrar(`Rosto cadastrado com ${amostras} amostras`, 'sucesso')
    } catch (e) {
      mostrar(mensagemDoCadastro(e))
    } finally {
      setCadastrando(false)
    }
    // o selo vem do servidor nos dois casos (no timeout ele volta a pendente)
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
      {cadastrando && <ModalDoRosto />}
    </>
  )
}
