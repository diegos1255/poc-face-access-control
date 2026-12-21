import { NavLink } from 'react-router'
import { useAuth } from '../hooks/useContextos'
import { IconeSair } from './ui/Icones'

const ITENS = [
  { rota: '/alunos', rotulo: 'Alunos', soAdmin: false },
  { rota: '/acessos', rotulo: 'Acessos', soAdmin: false },
  { rota: '/usuarios', rotulo: 'Usuários', soAdmin: true },
]

/**
 * Topo (mesmo do painel-nubank): marca à esquerda, telas no meio e, à direita, quem está conectado e Sair.
 * "Usuários" só aparece para o ADMIN. Até 768 px fica empilhado.
 */
export function Menu() {
  const { usuario, sair } = useAuth()
  const nome = usuario?.nome ?? ''
  const itens = ITENS.filter((item) => !item.soAdmin || usuario?.papel === 'ADMIN')
  return (
    <header className="sticky top-0 z-20 border-b border-purple-100 bg-white/95 backdrop-blur">
      <nav className="mx-auto flex max-w-6xl flex-col gap-3 px-4 py-3 md:flex-row md:items-center md:justify-between" aria-label="Menu principal">
        <span className="text-xl font-bold tracking-tight text-purple-700">Academia</span>
        <ul aria-label="Telas" className="flex flex-col gap-1 md:flex-row md:justify-center">
          {itens.map((item) => (
            <li key={item.rota}>
              <NavLink to={item.rota}
                className={({ isActive }) => `block rounded-full px-4 py-2 text-sm motion-safe:transition-colors ${isActive
                  ? 'bg-purple-100 font-semibold text-purple-800'
                  : 'text-zinc-600 hover:bg-purple-50 hover:text-purple-800'}`}>
                {item.rotulo}
              </NavLink>
            </li>
          ))}
        </ul>
        <div role="group" aria-label="Conta" className="flex items-center gap-3 md:justify-end">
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
      </nav>
    </header>
  )
}
