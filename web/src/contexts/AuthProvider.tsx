import { isAxiosError } from 'axios'
import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react'
import { useToast } from '../hooks/useContextos'
import { esquecerAtividade, marcarAtividadeAgora } from '../hooks/useInatividade'
import { EVENTO_SESSAO_EXPIRADA } from '../services/api'
import * as auth from '../services/auth'
import type { Credenciais, MenuItem, NovoAdmin, Usuario } from '../types/auth'
import { extractApiError } from '../utils/apiError'
import { encerrarSessaoDaAba, sessaoDaAba, sessaoNova } from '../utils/sessaoDaAba'
import { AuthContexto } from './contextos'

export const AVISO_SESSAO_EXPIRADA = 'Sua sessão expirou. Entre de novo.'
/** Sessão do usuário: descobre na abertura se há sessão ou se falta o primeiro acesso (REQ-10). */
export function AuthProvider({ children }: { children: ReactNode }) {
  const { mostrar } = useToast()
  const [usuario, setUsuario] = useState<Usuario | null>(null)
  const [menus, setMenus] = useState<MenuItem[]>([])
  const [sessao, setSessao] = useState<string | null>(null)
  const [primeiroAcesso, setPrimeiroAcesso] = useState(false)
  const [carregando, setCarregando] = useState(true)
  const [erroAoCarregar, setErroAoCarregar] = useState<string | null>(null)
  const [tentativa, setTentativa] = useState(0)
  const [aviso, setAviso] = useState<string | null>(null)

  useEffect(() => {
    let ativo = true
    // o estado também entrega o cookie XSRF-TOKEN para os POSTs
    auth.estado()
      .then(async (atual) => {
        const doPerfil = atual.usuario ? await auth.menus() : []
        if (!ativo) return
        setPrimeiroAcesso(atual.primeiroAcesso)
        setMenus(doPerfil)
        setSessao(atual.usuario ? sessaoDaAba(atual.usuario.id) : null)
        setUsuario(atual.usuario)
        setErroAoCarregar(null)
      })
      // 401 (sessão vencida entre o estado e os menus) já vai para o login pelo evento de sessão expirada
      .catch((erro) => ativo && !(isAxiosError(erro) && erro.response?.status === 401)
        && setErroAoCarregar(extractApiError(erro).mensagem))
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
    encerrarSessaoDaAba()
    setUsuario(null)
    setSessao(null)
    setAviso(motivo ?? null)
  }, [mostrar])

  useEffect(() => {
    const expirou = () => {
      encerrarSessaoDaAba()
      setUsuario(null)
      setSessao(null)
      setAviso(AVISO_SESSAO_EXPIRADA)
    }
    window.addEventListener(EVENTO_SESSAO_EXPIRADA, expirou)
    return () => window.removeEventListener(EVENTO_SESSAO_EXPIRADA, expirou)
  }, [])

  /** Login: menus do perfil, sessão nova da aba e o prazo de inatividade do zero. */
  const entrar = useCallback(async (credenciais: Credenciais) => {
    const logado = await auth.entrar(credenciais)
    let doPerfil: MenuItem[]
    try {
      doPerfil = await auth.menus()
    } catch (erro) {
      // sem os menus o painel não abre: o cookie recém-criado não pode ficar valendo
      await auth.sair().catch(() => undefined)
      throw erro
    }
    marcarAtividadeAgora()
    setSessao(sessaoNova(logado.id))
    setMenus(doPerfil)
    setUsuario(logado)
    setAviso(null)
  }, [])

  const recarregarMenus = useCallback(async () => {
    try {
      const doPerfil = await auth.menus()
      setMenus(doPerfil)
      return doPerfil
    } catch (erro) {
      // sem saber os menus, nenhuma tela abre (evita ir e voltar para a rota que deu 403)
      mostrar(extractApiError(erro).mensagem)
      setMenus([])
      return null
    }
  }, [mostrar])

  /** Cria o primeiro administrador e já entra com ele. */
  const criarPrimeiroAdmin = useCallback(async (dados: NovoAdmin) => {
    try {
      await auth.criarPrimeiroAdmin(dados)
    } catch (erro) {
      // 404: alguém já criou o primeiro usuário; a tela de primeiro acesso deixa de valer
      if (isAxiosError(erro) && erro.response?.status === 404) setPrimeiroAcesso(false)
      throw erro
    }
    setPrimeiroAcesso(false)
    await entrar({ email: dados.email, senha: dados.senha })
  }, [entrar])

  const valor = useMemo(
    () => ({
      usuario, menus, sessao, recarregarMenus, primeiroAcesso, carregando, erroAoCarregar, tentarDeNovo, entrar,
      criarPrimeiroAdmin, sair, aviso,
    }),
    [usuario, menus, sessao, recarregarMenus, primeiroAcesso, carregando, erroAoCarregar, tentarDeNovo, entrar,
      criarPrimeiroAdmin, sair, aviso],
  )
  return <AuthContexto.Provider value={valor}>{children}</AuthContexto.Provider>
}
