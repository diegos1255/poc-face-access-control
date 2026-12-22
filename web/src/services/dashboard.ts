import type { Dashboard } from '../types/dashboard'
import { api } from './api'

export async function obterDashboard(): Promise<Dashboard> {
  return (await api.get<Dashboard>('/dashboard')).data
}
