import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router'
import { Button } from '../components/ui/Button'
import { Card } from '../components/ui/Card'
import { Input } from '../components/ui/Input'
import { PageHeader } from '../components/ui/PageHeader'
import { useAbrirAluno } from '../hooks/useAbrirAluno'
import { useToast } from '../hooks/useContextos'
import { useFormulario } from '../hooks/useFormulario'
import { criarAluno, termoVigente } from '../services/alunos'
import type { Termo } from '../types/aluno'
import { extractApiError } from '../utils/apiError'
import { mascararCpf, mascararTelefone, somenteDigitos } from '../utils/format'

/** Novo aluno (REQ-10): dados, termo vigente e o aceite da biometria; sem o aceite, "Salvar" fica desabilitado. */
export default function NovoAluno() {
  const { mostrar } = useToast()
  const navegar = useNavigate()
  const abrirAluno = useAbrirAluno()
  const { campos, enviando, formulario, enviarCom } = useFormulario()
  const [termo, setTermo] = useState<Termo | null>(null)
  const [nome, setNome] = useState('')
  const [cpf, setCpf] = useState('')
  const [telefone, setTelefone] = useState('')
  const [email, setEmail] = useState('')
  const [consentiu, setConsentiu] = useState(false)

  useEffect(() => {
    let ativo = true
    termoVigente()
      .then((t) => ativo && setTermo(t))
      .catch((erro) => ativo && mostrar(extractApiError(erro).mensagem))
    return () => {
      ativo = false
    }
  }, [mostrar])

  async function salvar() {
    const aluno = await criarAluno({
      nome: nome.trim(),
      cpf: somenteDigitos(cpf),
      telefone: somenteDigitos(telefone) || null,
      email: email.trim() || null,
      consentimentoBiometria: true,
      versaoTermo: termo!.versao,
    })
    mostrar('Aluno cadastrado', 'sucesso')
    abrirAluno(aluno.id)
  }

  return (
    <>
      <PageHeader titulo="Novo aluno" descricao="O CPF, o telefone e o e-mail ficam cifrados no banco." />
      <form ref={formulario} onSubmit={enviarCom(salvar)} noValidate className="grid gap-6 md:grid-cols-2 md:items-start">
        <Card titulo="Dados do aluno">
          <div className="flex flex-col gap-4">
            <Input rotulo="Nome" autoComplete="off" value={nome} required onChange={(e) => setNome(e.target.value)} erro={campos.nome} />
            <Input rotulo="CPF" inputMode="numeric" value={cpf} required maxLength={14}
              onChange={(e) => setCpf(mascararCpf(e.target.value))} erro={campos.cpf} />
            <Input rotulo="Telefone (opcional)" inputMode="tel" value={telefone}
              onChange={(e) => setTelefone(mascararTelefone(e.target.value))} erro={campos.telefone} />
            <Input rotulo="E-mail (opcional)" type="email" value={email} onChange={(e) => setEmail(e.target.value)} erro={campos.email} />
          </div>
        </Card>
        <Card titulo="Termo de consentimento">
          {termo ? (
            <>
              <p className="mb-2 text-xs text-zinc-500">Versão {termo.versao}</p>
              <div tabIndex={0} aria-label="Texto do termo"
                className="max-h-64 overflow-y-auto rounded-xl border border-purple-100 bg-purple-50/50 p-4 text-sm whitespace-pre-line text-zinc-700">
                {termo.texto}
              </div>
            </>
          ) : <p className="text-sm text-zinc-500">Carregando o termo…</p>}
          <label className="mt-4 flex items-start gap-3 text-sm text-zinc-800">
            <input type="checkbox" checked={consentiu} onChange={(e) => setConsentiu(e.target.checked)}
              className="mt-0.5 h-4 w-4 accent-purple-700" />
            O aluno leu e autorizou o uso da biometria facial
          </label>
          {campos.consentimentoBiometria && <p className="mt-1 text-xs text-red-700">{campos.consentimentoBiometria}</p>}
          <div className="mt-6 flex justify-end gap-2">
            <Button variante="secundario" onClick={() => navegar('/alunos')}>Cancelar</Button>
            <Button type="submit" carregando={enviando} disabled={!consentiu || !termo}>Salvar</Button>
          </div>
        </Card>
      </form>
    </>
  )
}
