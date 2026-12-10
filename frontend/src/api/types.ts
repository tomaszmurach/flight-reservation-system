export type TripType = 'ONE_WAY' | 'ROUND_TRIP'

export interface Flight {
  id: number
  flightNumber: string
  origin: string
  destination: string
  departureDateTime: string
  returnDepartureDateTime: string | null
  durationMinutes: number
  tripType: TripType
  departed: boolean
  reservedSeats: string[]
}

export interface FlightRequest {
  flightNumber: string
  origin: string
  destination: string
  departureDateTime: string
  returnDepartureDateTime: string | null
  durationMinutes: number
  tripType: TripType
}

export interface FlightFilters {
  origin?: string
  destination?: string
  tripType?: TripType | ''
}

export interface FlightSeats {
  rows: number[]
  columns: string[]
  reservedSeats: string[]
  availableSeatsCount: number
}

export interface Passenger {
  id: number
  firstName: string
  lastName: string
  email: string
  phoneNumber: string
}

export interface PassengerRequest {
  firstName: string
  lastName: string
  email: string
  phoneNumber: string
}

export interface Reservation {
  id: number
  reservationNumber: string
  flightId: number
  flightNumber: string
  origin: string
  destination: string
  departureDateTime: string
  seatNumber: string
  passengerId: number
  passengerFullName: string
  passengerEmail: string
  passengerPhoneNumber: string
  departed: boolean
}

export interface ReservationRequest {
  flightId: number
  passengerId: number
  seatNumber: string
}

export interface ReservationFilters {
  flightId?: string
  passengerId?: string
  reservationNumber?: string
}

/** RFC 7807 problem document as returned by the backend's global exception handler. */
export interface ProblemDetail {
  type?: string
  title?: string
  status?: number
  detail?: string
  instance?: string
  timestamp?: string
  fieldErrors?: Record<string, string>
}
