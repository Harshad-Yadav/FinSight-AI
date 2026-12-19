import { afterEach, describe, expect, it } from 'vitest'
import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import App from './App.jsx'

afterEach(cleanup)

describe('FinSight navigation', () => {
  it('shows clearly labeled sample data on the signed-out dashboard', async () => {
    render(<MemoryRouter><App /></MemoryRouter>)
    expect(await screen.findByText('DEMO WORKSPACE')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Good morning, Alex' })).toBeInTheDocument()
  })

  it('opens a protected destination with a sign-in prompt', async () => {
    render(<MemoryRouter><App /></MemoryRouter>)
    fireEvent.click(await screen.findByRole('link', { name: 'Accounts' }))
    expect(await screen.findByRole('heading', { name: 'Sign in to continue' })).toBeInTheDocument()
  })
})
