import { useCallback } from 'react'
import { Outlet } from 'react-router'
import { useAuth } from '../hooks/useContextos'
import { useInatividade } from '../hooks/useInatividade'
import { useSemPermissao } from '../hooks/useSemPermissao'
import { MenuLateral, Topo } from './Menu'

export const AVISO_INATIVIDADE = 'Você ficou 15 minutos sem usar o painel. Entre de novo.'

/** Moldura das telas logadas: menu lateral, topo com a conta, saída por inatividade (RT-08) e o 403 de menu perdido (REQ-17). */
export function Layout() {
  const { usuario, sair } = useAuth()
  const expirar = useCallback(() => void sair(AVISO_INATIVIDADE), [sair])
  useInatividade(Boolean(usuario), expirar)
  useSemPermissao()
  return (
    <div className="min-h-screen bg-gradient-to-b from-purple-50/70 via-zinc-50 to-zinc-50 text-zinc-900 md:flex">
      <MenuLateral />
      <div className="min-w-0 flex-1">
        <Topo />
        <main className="mx-auto max-w-6xl px-4 py-8 md:px-8">
          <Outlet />
        </main>
      </div>
    </div>
  )
}
