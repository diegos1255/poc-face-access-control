import { isAxiosError } from 'axios'
import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react'
import { useToast } from '../hooks/useContextos'
import { esquecerAtividade, marcarAtividadeAgora } from '../hooks/useInatividade'
import { EVENTO_SESSAO_EXPIRADA } from '../services/api'
import * as auth from '../services/auth'
import type { Credenciais, NovoAdmin, Usuario } from '../types/auth'
import { extractApiError } from '../utils/apiError'
import { AuthContexto } from './contextos'

export const AVISO_SESSAO_EXPIRADA = 'Sua sessão expirou. Entre de novo.'

/** Sessão do usuário: descobre na abertura se há sessão ou se falta o primeiro acesso (REQ-10). */
export function AuthProvider({ children }: { children: ReactNode }) {
  const { mostrar } = useToast()
  const [usuario, setUsuario] = useState<Usuario | null>(null)
  const [primeiroAcesso, setPrimeiroAcesso] = useState(false)
  const [carregando, setCarregando] = useState(true)
  const [erroAoCarregar, setErroAoCarregar] = useState<string | null>(null)
  const [tentativa, setTentativa] = useState(0)
  const [aviso, setAviso] = useState<string | null>(null)

  useEffect(() => {
    let ativo = true
    // o estado também entrega o cookie XSRF-TOKEN para os POSTs
    auth.estado()
      .then((atual) => {
        if (!ativo) return
        setPrimeiroAcesso(atual.primeiroAcesso)
        setUsuario(atual.usuario)
        setErroAoCarregar(null)
      })
      .catch((erro) => ativo && setErroAoCarregar(extractApiError(erro).mensagem))
      .finally(() => ativo && setCarregando(false))
    return () => {
      ativo = false
    }
  }, [tentativa])

  const tentarDeNovo = useCallback(() => {
    setErroAoCarregar(null)
    setCarregando(true)
    setTentativa((t) => t + 1)
  }, [])

  /** Nunca rejeita: a tela sai sempre (não deixa dado à mostra) e avisa se o servidor não encerrou a sessão. */
  const sair = useCallback(async (motivo?: string) => {
    try {
      await auth.sair()
    } catch (erro) {
      mostrar(`Não foi possível encerrar a sessão no servidor: ${extractApiError(erro).mensagem}`)
    }
    esquecerAtividade()
    setUsuario(null)
    setAviso(motivo ?? null)
  }, [mostrar])

  useEffect(() => {
    const expirou = () => {
      setUsuario(null)
      setAviso(AVISO_SESSAO_EXPIRADA)
    }
    window.addEventListener(EVENTO_SESSAO_EXPIRADA, expirou)
    return () => window.removeEventListener(EVENTO_SESSAO_EXPIRADA, expirou)
  }, [])

  const entrar = useCallback(async (credenciais: Credenciais) => {
    const logado = await auth.entrar(credenciais)
    marcarAtividadeAgora()
    setUsuario(logado)
    setAviso(null)
  }, [])

  /** Cria o ADMIN e já entra com ele. */
  const criarPrimeiroAdmin = useCallback(async (dados: NovoAdmin) => {
    try {
      await auth.criarPrimeiroAdmin(dados)
    } catch (erro) {
      // 404: alguém já criou o primeiro usuário; a tela de primeiro acesso deixa de valer
      if (isAxiosError(erro) && erro.response?.status === 404) setPrimeiroAcesso(false)
      throw erro
    }
    setPrimeiroAcesso(false)
    const logado = await auth.entrar({ email: dados.email, senha: dados.senha })
    marcarAtividadeAgora()
    setUsuario(logado)
  }, [])

  const valor = useMemo(
    () => ({ usuario, primeiroAcesso, carregando, erroAoCarregar, tentarDeNovo, entrar, criarPrimeiroAdmin, sair, aviso }),
    [usuario, primeiroAcesso, carregando, erroAoCarregar, tentarDeNovo, entrar, criarPrimeiroAdmin, sair, aviso],
  )
  return <AuthContexto.Provider value={valor}>{children}</AuthContexto.Provider>
}
