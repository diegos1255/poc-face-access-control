import { useEffect } from 'react'
import { Navigate, Outlet } from 'react-router'
import { Button } from '../components/ui/Button'
import { useAuth, useToast } from '../hooks/useContextos'
import type { Papel } from '../types/auth'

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

/** Login e primeiro acesso: quem já está logado vai para o início. */
export function RotaDeEntrada() {
  const { usuario, carregando, erroAoCarregar } = useAuth()
  if (carregando || erroAoCarregar) return <Esperando />
  if (usuario) return <Navigate to="/alunos" replace />
  return <Outlet />
}

function SemPermissao() {
  const { mostrar } = useToast()
  useEffect(() => mostrar('Sem permissão'), [mostrar])
  return <Navigate to="/alunos" replace />
}

/** Telas de um papel só (ex.: usuários do painel, só ADMIN); os outros voltam para Alunos com aviso. */
export function RotaDoPapel({ papel }: { papel: Papel }) {
  const { usuario } = useAuth()
  if (usuario?.papel !== papel) return <SemPermissao />
  return <Outlet />
}
