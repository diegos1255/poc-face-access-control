import { isAxiosError } from 'axios'
import { useEffect, useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import { BadgeBiometria, BadgeSituacao } from '../components/ui/BadgeSituacao'
import { Button } from '../components/ui/Button'
import { IconeLapis } from '../components/ui/Icones'
import { Input } from '../components/ui/Input'
import { PageHeader } from '../components/ui/PageHeader'
import { Paginacao } from '../components/ui/Paginacao'
import { Table, type Coluna } from '../components/ui/Table'
import { useAbrirAluno } from '../hooks/useAbrirAluno'
import { useToast } from '../hooks/useContextos'
import { buscarPorCpf, listarAlunos } from '../services/alunos'
import type { Pagina } from '../types/api'
import type { Aluno } from '../types/aluno'
import { extractApiError } from '../utils/apiError'
import { formatDate, mascararCpf, somenteDigitos } from '../utils/format'

/** Colunas da lista; "Editar" abre o detalhe sem o id na URL (REQ-18). */
function colunas(abrir: (id: string) => void): Coluna<Aluno>[] {
  return [
    { titulo: 'Nome', valor: (a) => <span className="font-medium">{a.nome}</span> },
    { titulo: 'CPF', valor: (a) => <span className="tabular-nums">{a.cpfMascarado}</span> },
    { titulo: 'Situação', valor: (a) => <BadgeSituacao situacao={a.situacao} /> },
    { titulo: 'Biometria', valor: (a) => <BadgeBiometria biometria={a.biometria} /> },
    { titulo: 'Cadastrado em', valor: (a) => formatDate(a.criadoEm) },
    {
      titulo: 'Ações',
      alinhamento: 'direita',
      valor: (a) => (
        <Button variante="secundario" aria-label={`Editar ${a.nome}`} onClick={() => abrir(a.id)}
          className="inline-flex items-center gap-1.5">
          <IconeLapis className="h-4 w-4" />
          Editar
        </Button>
      ),
    },
  ]
}

/** Tela inicial (REQ-10): lista por nome, busca por CPF e "Novo aluno". */
export default function Alunos() {
  const { mostrar } = useToast()
  const abrirAluno = useAbrirAluno()
  const [filtro, setFiltro] = useState('')
  const [nome, setNome] = useState('')
  const [pagina, setPagina] = useState(1)
  const [recarga, setRecarga] = useState(0)
  const [dados, setDados] = useState<Pagina<Aluno> | null>(null)
  const [carregando, setCarregando] = useState(true)
  const [cpf, setCpf] = useState('')
  const [buscandoCpf, setBuscandoCpf] = useState(false)

  useEffect(() => {
    let ativo = true
    listarAlunos(nome, pagina - 1)
      .then((resposta) => ativo && setDados(resposta))
      .catch((erro) => ativo && mostrar(extractApiError(erro).mensagem))
      .finally(() => ativo && setCarregando(false))
    return () => {
      ativo = false
    }
  }, [nome, pagina, recarga, mostrar])

  function filtrar(evento: FormEvent) {
    evento.preventDefault()
    setCarregando(true)
    setPagina(1)
    setNome(filtro.trim())
    setRecarga((r) => r + 1) // a mesma busca de novo também recarrega (senão o esqueleto não some)
  }

  async function buscar(evento: FormEvent) {
    evento.preventDefault()
    if (buscandoCpf) return
    setBuscandoCpf(true)
    try {
      const aluno = await buscarPorCpf(somenteDigitos(cpf))
      abrirAluno(aluno.id)
    } catch (erro) {
      const naoAchou = isAxiosError(erro) && erro.response?.status === 404
      const { mensagem, campos } = extractApiError(erro)
      mostrar(naoAchou ? 'Nenhum aluno com esse CPF.' : (campos.cpf ?? mensagem), naoAchou ? 'info' : 'erro')
    } finally {
      setBuscandoCpf(false)
    }
  }

  return (
    <>
      <PageHeader titulo="Alunos" descricao="Cadastro dos alunos e do rosto para a catraca."
        acoes={<Link to="/alunos/novo" className="rounded-xl bg-purple-700 px-4 py-2.5 text-sm font-semibold text-white shadow-sm shadow-purple-700/20 hover:bg-purple-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-purple-700">Novo aluno</Link>} />
      <div className="mb-6 grid gap-4 rounded-2xl border border-zinc-100 bg-white p-4 shadow-sm md:grid-cols-2">
        <form onSubmit={filtrar} className="flex items-end gap-2" role="search" aria-label="Filtro por nome">
          <div className="flex-1">
            <Input rotulo="Buscar por nome" value={filtro} onChange={(e) => setFiltro(e.target.value)} />
          </div>
          <Button type="submit" variante="secundario">Buscar</Button>
        </form>
        <form onSubmit={buscar} className="flex items-end gap-2" role="search" aria-label="Busca por CPF">
          <div className="flex-1">
            <Input rotulo="Buscar por CPF" inputMode="numeric" value={cpf} onChange={(e) => setCpf(mascararCpf(e.target.value))} />
          </div>
          <Button type="submit" variante="secundario" carregando={buscandoCpf} disabled={somenteDigitos(cpf).length !== 11}>Abrir</Button>
        </form>
      </div>
      <Table colunas={colunas(abrirAluno)} linhas={dados?.itens ?? []} chave={(a) => a.id} carregando={carregando}
        vazio={nome ? 'Nenhum aluno com esse nome.' : 'Nenhum aluno cadastrado'} />
      <Paginacao pagina={pagina} total={dados?.totalPaginas ?? 0} aoMudar={(p) => {
        setCarregando(true)
        setPagina(p)
      }} />
    </>
  )
}
