import type { ComponentType, SVGProps } from 'react'
import { NavLink } from 'react-router'
import { useAuth } from '../hooks/useContextos'
import { menusComTela, TELAS } from '../utils/menus'
import { IconeAcessos, IconeAlunos, IconeDashboard, IconeSair, IconeUsuarios } from './ui/Icones'

const ICONE_DA_TELA: Record<string, ComponentType<SVGProps<SVGSVGElement>>> = {
  [TELAS.dashboard]: IconeDashboard,
  [TELAS.alunos]: IconeAlunos,
  [TELAS.acessos]: IconeAcessos,
  [TELAS.usuarios]: IconeUsuarios,
}

/**
 * Menu lateral: marca no alto e as telas, que são os menus do perfil vindos da API, na ordem dela (REQ-17).
 * Abaixo de 768 px vira uma faixa no alto, com as telas lado a lado.
 */
export function MenuLateral() {
  const { menus } = useAuth()
  const itens = menusComTela(menus)
  return (
    <aside className="border-b border-purple-100 bg-white md:sticky md:top-0 md:flex md:h-screen md:w-60 md:shrink-0 md:flex-col md:border-r md:border-b-0">
      <nav aria-label="Menu principal" className="flex flex-col gap-3 px-4 py-3 md:gap-6 md:px-3 md:py-5">
        <span className="px-3 text-xl font-bold tracking-tight text-purple-700">Academia</span>
        <ul aria-label="Telas" className="flex flex-wrap gap-1 md:flex-col">
          {itens.map((item) => {
            const Icone = ICONE_DA_TELA[item.rota] ?? IconeDashboard
            return (
              <li key={item.codigo}>
                <NavLink to={item.rota}
                  className={({ isActive }) => `flex items-center gap-3 rounded-xl px-3 py-2.5 text-sm font-medium motion-safe:transition-colors ${isActive
                    ? 'bg-purple-100 font-semibold text-purple-800'
                    : 'text-zinc-600 hover:bg-purple-50 hover:text-purple-800'}`}>
                  <Icone className="h-5 w-5 shrink-0" />
                  {item.rotulo}
                </NavLink>
              </li>
            )
          })}
        </ul>
      </nav>
    </aside>
  )
}

/** Topo: só quem está conectado e o Sair, à direita. */
export function Topo() {
  const { usuario, sair } = useAuth()
  const nome = usuario?.nome ?? ''
  return (
    <header className="sticky top-0 z-20 border-b border-purple-100 bg-white/95 backdrop-blur">
      <div role="group" aria-label="Conta" className="flex h-16 items-center justify-end gap-4 px-4 md:px-8">
        <div className="flex items-center gap-2">
          <span aria-hidden="true" className="flex h-9 w-9 items-center justify-center rounded-full bg-purple-700 text-sm font-semibold text-white uppercase">
            {nome.charAt(0)}
          </span>
          <p className="text-sm leading-tight">
            <span className="block text-xs text-zinc-500">Conectado como</span>{' '}
            <span className="font-medium text-zinc-900">{nome}</span>
          </p>
        </div>
        <button type="button" onClick={() => void sair()}
          className="flex items-center gap-2 rounded-xl bg-purple-700 px-4 py-2 text-sm font-semibold text-white shadow-sm shadow-purple-700/20 hover:bg-purple-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-purple-700">
          <IconeSair className="h-4 w-4" />
          Sair
        </button>
      </div>
    </header>
  )
}
