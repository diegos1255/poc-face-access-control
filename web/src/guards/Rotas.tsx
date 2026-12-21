import { useEffect } from 'react'
import { Navigate, Outlet, useLocation } from 'react-router'
import { Button } from '../components/ui/Button'
import { useAuth, useToast } from '../hooks/useContextos'
import { SEM_PERMISSAO } from '../utils/apiError'
import { rotaPadrao, rotaPermitida } from '../utils/menus'

/** Enquanto carrega ou quando falhou, nenhuma rota decide entre login e primeiro acesso. */
function Esperando() {
  const { erroAoCarregar, tentarDeNovo } = useAuth()
  if (!erroAoCarregar) return <p className="p-8 text-sm text-zinc-500">Carregando…</p>
  return (
    <main className="flex min-h-screen items-center justify-center bg-zinc-50 p-4">
      <div role="alert" className="w-full max-w-sm rounded-xl border border-zinc-200 bg-white p-6 shadow-sm">
        <h1 className="text-lg font-semibold">Não foi possível verificar a sessão</h1>
        <p className="mt-2 mb-4 text-sm text-zinc-600">{erroAoCarregar}</p>
        <Button onClick={tentarDeNovo}>Tentar de novo</Button>
      </div>
    </main>
  )
}

/** Só com sessão (RT-08); sem nenhum usuário criado, vai para o primeiro acesso. */
export function RotaProtegida() {
  const { usuario, primeiroAcesso, carregando, erroAoCarregar } = useAuth()
  if (carregando || erroAoCarregar) return <Esperando />
  if (!usuario) return <Navigate to={primeiroAcesso ? '/primeiro-acesso' : '/login'} replace />
  return <Outlet />
}

/** Login e primeiro acesso: quem já está logado vai para o início (a primeira tela do perfil). */
export function RotaDeEntrada() {
  const { usuario, carregando, erroAoCarregar } = useAuth()
  if (carregando || erroAoCarregar) return <Esperando />
  if (usuario) return <Navigate to="/" replace />
  return <Outlet />
}

/** "/": a primeira tela do perfil ou, sem nenhuma, o aviso com Sair (sem laço de redirecionamento). */
export function Inicio() {
  const { menus, sair } = useAuth()
  const padrao = rotaPadrao(menus)
  if (padrao) return <Navigate to={padrao} replace />
  return (
    <div role="status" className="mx-auto max-w-md rounded-2xl border border-zinc-100 bg-white p-6 text-center shadow-sm">
      <p className="text-sm text-zinc-700">Seu perfil não tem acesso a nenhuma tela.</p>
      <Button className="mt-4" onClick={() => void sair()}>Sair</Button>
    </div>
  )
}

function SemPermissao() {
  const { menus } = useAuth()
  const { mostrar } = useToast()
  useEffect(() => mostrar(SEM_PERMISSAO), [mostrar])
  return <Navigate to={rotaPadrao(menus) ?? '/'} replace />
}

/** Só abre a rota de um menu do perfil, ou uma subrota dela (REQ-17); as outras voltam para a rota padrão. */
export function RotaDoMenu() {
  const { menus } = useAuth()
  const { pathname } = useLocation()
  if (!rotaPermitida(menus, pathname)) return <SemPermissao />
  return <Outlet />
}
