import { buildQuery, request } from './client'
import type { Reservation, ReservationFilters, ReservationRequest } from './types'

export const reservationsApi = {
  list: (filters: ReservationFilters = {}, signal?: AbortSignal) =>
    request<Reservation[]>(`/reservations${buildQuery({ ...filters })}`, { signal }),
  create: (body: ReservationRequest) => request<Reservation>('/reservations', { method: 'POST', body }),
  update: (id: number, body: ReservationRequest) =>
    request<Reservation>(`/reservations/${id}`, { method: 'PUT', body }),
  remove: (id: number) => request<void>(`/reservations/${id}`, { method: 'DELETE' }),
}
