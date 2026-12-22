import type { SVGProps } from 'react'

/** Ícones de traço (24×24, cor do texto), só decorativos: o rótulo fica no botão ou no bloco. */
function Icone({ children, ...props }: SVGProps<SVGSVGElement>) {
  return (
    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth={1.8} strokeLinecap="round" strokeLinejoin="round"
      aria-hidden="true" focusable="false" className="h-5 w-5" {...props}>
      {children}
    </svg>
  )
}

export function IconeOlho(props: SVGProps<SVGSVGElement>) {
  return (
    <Icone {...props}>
      <path d="M2.5 12s3.5-7 9.5-7 9.5 7 9.5 7-3.5 7-9.5 7-9.5-7-9.5-7Z" />
      <circle cx="12" cy="12" r="3" />
    </Icone>
  )
}

export function IconeOlhoFechado(props: SVGProps<SVGSVGElement>) {
  return (
    <Icone {...props}>
      <path d="M3 3l18 18" />
      <path d="M10.6 5.1A9.7 9.7 0 0 1 12 5c6 0 9.5 7 9.5 7a17 17 0 0 1-2.6 3.5M6.6 6.6C4 8.3 2.5 12 2.5 12s3.5 7 9.5 7a9.4 9.4 0 0 0 4.4-1.1" />
      <path d="M9.9 9.9a3 3 0 0 0 4.2 4.2" />
    </Icone>
  )
}

export function IconeSair(props: SVGProps<SVGSVGElement>) {
  return (
    <Icone {...props}>
      <path d="M15 4h3a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2h-3M10 16l4-4-4-4M14 12H4" />
    </Icone>
  )
}

export function IconeCamera(props: SVGProps<SVGSVGElement>) {
  return (
    <Icone {...props}>
      <path d="M3 8.5A2.5 2.5 0 0 1 5.5 6h1.8l1.5-2h6.4l1.5 2h1.8A2.5 2.5 0 0 1 21 8.5v9a2.5 2.5 0 0 1-2.5 2.5h-13A2.5 2.5 0 0 1 3 17.5Z" />
      <circle cx="12" cy="13" r="3.5" />
    </Icone>
  )
}

export function IconeLapis(props: SVGProps<SVGSVGElement>) {
  return (
    <Icone {...props}>
      <path d="M16.9 3.6a2.1 2.1 0 0 1 3 3L8.5 18 4 19.5l1.5-4.5L16.9 3.6Z" />
      <path d="M14.5 6l3.5 3.5" />
    </Icone>
  )
}

export function IconeDashboard(props: SVGProps<SVGSVGElement>) {
  return (
    <Icone {...props}>
      <rect x="3" y="3" width="7" height="9" rx="1.5" />
      <rect x="14" y="3" width="7" height="5" rx="1.5" />
      <rect x="14" y="12" width="7" height="9" rx="1.5" />
      <rect x="3" y="16" width="7" height="5" rx="1.5" />
    </Icone>
  )
}

export function IconeAlunos(props: SVGProps<SVGSVGElement>) {
  return (
    <Icone {...props}>
      <circle cx="9" cy="8" r="4" />
      <path d="M2 21c0-4 3-7 7-7s7 3 7 7M17 11a3 3 0 1 0 0-6M22 21c0-3-2-5.5-5-6" />
    </Icone>
  )
}

export function IconeAcessos(props: SVGProps<SVGSVGElement>) {
  return (
    <Icone {...props}>
      <path d="M4 4h4v16H4ZM11 12h9M16 8l4 4-4 4" />
    </Icone>
  )
}

export function IconeUsuarios(props: SVGProps<SVGSVGElement>) {
  return (
    <Icone {...props}>
      <circle cx="12" cy="8" r="4" />
      <path d="M4 21c0-4 4-7 8-7s8 3 8 7" />
    </Icone>
  )
}
