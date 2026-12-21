import { isAxiosError } from 'axios'
import { useState } from 'react'
import { Navigate } from 'react-router'
import { TelaDeEntrada } from '../components/TelaDeEntrada'
import { Button } from '../components/ui/Button'
import { Input } from '../components/ui/Input'
import { useAuth, useToast } from '../hooks/useContextos'
import { useFormulario } from '../hooks/useFormulario'

export const DICA_DA_SENHA = 'No mínimo 10 caracteres, com letra e número.'

export default function PrimeiroAcesso() {
  const { criarPrimeiroAdmin, primeiroAcesso } = useAuth()
  const { mostrar } = useToast()
  const { campos, enviando, formulario, enviarCom } = useFormulario()
  const [nome, setNome] = useState('')
  const [email, setEmail] = useState('')
  const [senha, setSenha] = useState('')
  const [confirmacao, setConfirmacao] = useState('')
  if (!primeiroAcesso) return <Navigate to="/login" replace />

  const validar = (): Record<string, string> => (senha !== confirmacao ? { confirmacao: 'As senhas não conferem.' } : {})

  /** 404: alguém já criou o primeiro usuário; a tela vai para o login. */
  function jaExisteUsuario(erro: unknown) {
    if (isAxiosError(erro) && erro.response?.status === 404) {
      mostrar('O primeiro usuário já foi criado. Entre com ele.', 'info')
      return true
    }
    return false
  }

  return (
    <TelaDeEntrada titulo="Primeiro acesso" descricao="Crie o administrador do painel. Depois ele cadastra os usuários da recepção.">
      <form ref={formulario} onSubmit={enviarCom(() => criarPrimeiroAdmin({ nome, email, senha }), validar, jaExisteUsuario)}
        className="flex flex-col gap-4" noValidate>
        <Input rotulo="Nome" autoComplete="name" value={nome} required onChange={(e) => setNome(e.target.value)} erro={campos.nome} />
        <Input rotulo="E-mail" type="email" autoComplete="username" value={email} required
          onChange={(e) => setEmail(e.target.value)} erro={campos.email} />
        <Input rotulo="Senha" type="password" autoComplete="new-password" value={senha} required
          onChange={(e) => setSenha(e.target.value)} erro={campos.senha} />
        {!campos.senha && <p className="-mt-2 text-xs text-zinc-500">{DICA_DA_SENHA}</p>}
        <Input rotulo="Confirme a senha" type="password" autoComplete="new-password" value={confirmacao} required
          onChange={(e) => setConfirmacao(e.target.value)} erro={campos.confirmacao} />
        <Button type="submit" carregando={enviando}>Criar administrador e entrar</Button>
      </form>
    </TelaDeEntrada>
  )
}
