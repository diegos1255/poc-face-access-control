import { render, screen } from '@testing-library/react'
import App from './App'

describe('App', () => {
  it('mostra o título do painel da academia', () => {
    render(<App />)

    expect(screen.getByRole('heading', { name: 'Painel da academia' })).toBeInTheDocument()
  })
})
