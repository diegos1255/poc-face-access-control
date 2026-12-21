import { useState } from 'react'
import { Navigate } from 'react-router'
import { TelaDeEntrada } from '../components/TelaDeEntrada'
import { Button } from '../components/ui/Button'
import { Input } from '../components/ui/Input'
import { useAuth } from '../hooks/useContextos'
import { useFormulario } from '../hooks/useFormulario'

export default function Login() {
  const { entrar, primeiroAcesso, aviso } = useAuth()
  const { campos, enviando, formulario, enviarCom } = useFormulario()
  const [email, setEmail] = useState('')
  const [senha, setSenha] = useState('')
  if (primeiroAcesso) return <Navigate to="/primeiro-acesso" replace />
  return (
    <TelaDeEntrada titulo="Entrar" descricao="Use o e-mail e a senha do seu usuário do painel.">
      {aviso && <p role="status" className="mb-4 rounded-lg bg-amber-50 px-3 py-2 text-sm text-amber-800">{aviso}</p>}
      <form ref={formulario} onSubmit={enviarCom(() => entrar({ email, senha }))} className="flex flex-col gap-4" noValidate>
        <Input rotulo="E-mail" type="email" autoComplete="username" value={email} required
          onChange={(e) => setEmail(e.target.value)} erro={campos.email} />
        <Input rotulo="Senha" type="password" autoComplete="current-password" value={senha} required
          onChange={(e) => setSenha(e.target.value)} erro={campos.senha} />
        <Button type="submit" carregando={enviando}>Entrar</Button>
      </form>
    </TelaDeEntrada>
  )
}
