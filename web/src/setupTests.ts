import '@testing-library/jest-dom/vitest'

// a sessão do painel e o aluno aberto ficam no sessionStorage (REQ-18): cada teste começa sem eles
beforeEach(() => sessionStorage.clear())

// o jsdom não tem ResizeObserver; o ResponsiveContainer do Recharts fica no tamanho inicial
globalThis.ResizeObserver ??= class {
  observe() {}
  unobserve() {}
  disconnect() {}
}
