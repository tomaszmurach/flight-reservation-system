import { buildQuery, request } from './client'
import type { Flight, FlightFilters, FlightRequest, FlightSeats } from './types'

export const flightsApi = {
  list: (filters: FlightFilters = {}, signal?: AbortSignal) =>
    request<Flight[]>(`/flights${buildQuery({ ...filters })}`, { signal }),
  seats: (id: number, signal?: AbortSignal) => request<FlightSeats>(`/flights/${id}/seats`, { signal }),
  create: (body: FlightRequest) => request<Flight>('/flights', { method: 'POST', body }),
  update: (id: number, body: FlightRequest) => request<Flight>(`/flights/${id}`, { method: 'PUT', body }),
  remove: (id: number) => request<void>(`/flights/${id}`, { method: 'DELETE' }),
}
