import { useEffect, useState } from 'react'
import { Button } from '../components/ui/Button'
import { ConfirmModal } from '../components/ui/ConfirmModal'
import { Input } from '../components/ui/Input'
import { Modal } from '../components/ui/Modal'
import { PageHeader } from '../components/ui/PageHeader'
import { Select } from '../components/ui/Select'
import { Table, type Coluna } from '../components/ui/Table'
import { useAuth, useToast } from '../hooks/useContextos'
import { useFormulario } from '../hooks/useFormulario'
import { alterarAtivo, criarUsuario, listarUsuarios } from '../services/usuarios'
import type { Papel } from '../types/auth'
import type { UsuarioPainel } from '../types/usuario'
import { extractApiError } from '../utils/apiError'
import { DICA_DA_SENHA } from './PrimeiroAcesso'

const PAPEIS: { valor: Papel; texto: string }[] = [
  { valor: 'RECEPCAO', texto: 'Recepção' },
  { valor: 'ADMIN', texto: 'Administrador' },
]
const TEXTO_DO_PAPEL: Record<Papel, string> = { RECEPCAO: 'Recepção', ADMIN: 'Administrador' }

/** Usuários do painel (só ADMIN, REQ-10): lista, novo usuário e desativar. */
export default function UsuariosPainel() {
  const { usuario: eu } = useAuth()
  const { mostrar } = useToast()
  const [usuarios, setUsuarios] = useState<UsuarioPainel[]>([])
  const [carregando, setCarregando] = useState(true)
  const [novoAberto, setNovoAberto] = useState(false)
  const [desativar, setDesativar] = useState<UsuarioPainel | null>(null)
  const [alterando, setAlterando] = useState<string | null>(null)
  const [versao, setVersao] = useState(0)

  useEffect(() => {
    let ativo = true
    listarUsuarios()
      .then((lista) => ativo && setUsuarios(lista))
      .catch((erro) => ativo && mostrar(extractApiError(erro).mensagem))
      .finally(() => ativo && setCarregando(false))
    return () => {
      ativo = false
    }
  }, [versao, mostrar])

  async function mudarAtivo(alvo: UsuarioPainel, ativo: boolean) {
    setDesativar(null)
    setAlterando(alvo.id)
    try {
      await alterarAtivo(alvo.id, ativo)
      mostrar(ativo ? 'Usuário reativado' : 'Usuário desativado', 'sucesso')
      setVersao((v) => v + 1)
    } catch (erro) {
      mostrar(extractApiError(erro).mensagem)
    } finally {
      setAlterando(null)
    }
  }

  const colunas: Coluna<UsuarioPainel>[] = [
    { titulo: 'Nome', valor: (u) => <span className="font-medium">{u.nome}</span> },
    { titulo: 'E-mail', valor: (u) => u.email },
    { titulo: 'Papel', valor: (u) => TEXTO_DO_PAPEL[u.papel] },
    { titulo: 'Situação', valor: (u) => (u.ativo ? 'Ativo' : 'Desativado') },
    {
      titulo: 'Ações',
      alinhamento: 'direita',
      valor: (u) => u.id === eu?.id ? <span className="text-xs text-zinc-500">Você</span> : (
        u.ativo
          ? <Button variante="secundario" carregando={alterando === u.id} onClick={() => setDesativar(u)}>Desativar</Button>
          : <Button variante="secundario" carregando={alterando === u.id} onClick={() => void mudarAtivo(u, true)}>Reativar</Button>
      ),
    },
  ]

  return (
    <>
      <PageHeader titulo="Usuários do painel" descricao="Quem pode entrar no painel da academia."
        acoes={<Button onClick={() => setNovoAberto(true)}>Novo usuário</Button>} />
      <Table colunas={colunas} linhas={usuarios} chave={(u) => u.id} carregando={carregando} vazio="Nenhum usuário." />
      {novoAberto && (
        <NovoUsuarioModal aoFechar={() => setNovoAberto(false)} aoCriar={() => {
          setNovoAberto(false)
          setVersao((v) => v + 1)
        }} />
      )}
      {desativar && (
        <ConfirmModal titulo="Desativar usuário?" mensagem={`${desativar.nome} não vai mais conseguir entrar, e a sessão aberta dele é encerrada.`}
          confirmar="Desativar" aoConfirmar={() => void mudarAtivo(desativar, false)} aoCancelar={() => setDesativar(null)} />
      )}
    </>
  )
}

function NovoUsuarioModal({ aoFechar, aoCriar }: { aoFechar: () => void; aoCriar: () => void }) {
  const { mostrar } = useToast()
  const { campos, enviando, formulario, enviarCom } = useFormulario()
  const [nome, setNome] = useState('')
  const [email, setEmail] = useState('')
  const [senha, setSenha] = useState('')
  const [papel, setPapel] = useState<Papel>('RECEPCAO')

  async function criar() {
    await criarUsuario({ nome: nome.trim(), email: email.trim(), senha, papel })
    mostrar('Usuário criado', 'sucesso')
    aoCriar()
  }

  return (
    <Modal titulo="Novo usuário" aoFechar={aoFechar}>
      <form ref={formulario} onSubmit={enviarCom(criar)} noValidate className="flex flex-col gap-4">
        <Input rotulo="Nome" value={nome} required onChange={(e) => setNome(e.target.value)} erro={campos.nome} />
        <Input rotulo="E-mail" type="email" autoComplete="off" value={email} required onChange={(e) => setEmail(e.target.value)} erro={campos.email} />
        <Input rotulo="Senha" type="password" autoComplete="new-password" value={senha} required
          onChange={(e) => setSenha(e.target.value)} erro={campos.senha} />
        {!campos.senha && <p className="-mt-2 text-xs text-zinc-500">{DICA_DA_SENHA}</p>}
        <Select rotulo="Papel" value={papel} opcoes={PAPEIS} onChange={(e) => setPapel(e.target.value as Papel)} erro={campos.papel} />
        <div className="flex justify-end gap-2">
          <Button variante="secundario" onClick={aoFechar}>Cancelar</Button>
          <Button type="submit" carregando={enviando}>Criar usuário</Button>
        </div>
      </form>
    </Modal>
  )
}
