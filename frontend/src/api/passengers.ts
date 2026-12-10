import { buildQuery, request } from './client'
import type { Passenger, PassengerRequest } from './types'

export const passengersApi = {
  list: (search = '', signal?: AbortSignal) => request<Passenger[]>(`/passengers${buildQuery({ search })}`, { signal }),
  create: (body: PassengerRequest) => request<Passenger>('/passengers', { method: 'POST', body }),
  update: (id: number, body: PassengerRequest) => request<Passenger>(`/passengers/${id}`, { method: 'PUT', body }),
  remove: (id: number) => request<void>(`/passengers/${id}`, { method: 'DELETE' }),
}
