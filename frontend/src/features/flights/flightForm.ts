import type { Flight, FlightRequest, TripType } from '../../api/types'
import { fromDateTimeInput, toDateTimeInput, toEpochMinutes } from '../../utils/format'

/** Raw form state: everything is kept as the text of its input until the request is built. */
export interface FlightFormValues {
  flightNumber: string
  origin: string
  destination: string
  departureDateTime: string
  returnDepartureDateTime: string
  durationMinutes: string
  tripType: TripType
}

export type FlightFormErrors = Partial<Record<keyof FlightFormValues, string>>

export const FLIGHT_FORM_FIELDS: readonly (keyof FlightFormValues)[] = [
  'flightNumber',
  'origin',
  'destination',
  'departureDateTime',
  'returnDepartureDateTime',
  'durationMinutes',
  'tripType',
]

export const EMPTY_FLIGHT_FORM: FlightFormValues = {
  flightNumber: '',
  origin: '',
  destination: '',
  departureDateTime: '',
  returnDepartureDateTime: '',
  durationMinutes: '',
  tripType: 'ONE_WAY',
}

const FLIGHT_NUMBER_PATTERN = /^[A-Z0-9]{2,10}$/
const MAX_PLACE_LENGTH = 100
const MIN_DURATION = 15
const MAX_DURATION = 1440

export function toFlightFormValues(flight: Flight): FlightFormValues {
  return {
    flightNumber: flight.flightNumber,
    origin: flight.origin,
    destination: flight.destination,
    departureDateTime: toDateTimeInput(flight.departureDateTime),
    returnDepartureDateTime: toDateTimeInput(flight.returnDepartureDateTime),
    durationMinutes: String(flight.durationMinutes),
    tripType: flight.tripType,
  }
}

/** Mirrors the API's rules so most mistakes are caught before a request; the API stays the source of truth. */
export function validateFlightForm(values: FlightFormValues): FlightFormErrors {
  const errors: FlightFormErrors = {}
  const flightNumber = values.flightNumber.trim().toUpperCase()
  const origin = values.origin.trim()
  const destination = values.destination.trim()

  if (flightNumber === '') {
    errors.flightNumber = 'must not be blank'
  } else if (!FLIGHT_NUMBER_PATTERN.test(flightNumber)) {
    errors.flightNumber = 'must consist of 2 to 10 letters or digits'
  }

  if (origin === '') {
    errors.origin = 'must not be blank'
  } else if (origin.length > MAX_PLACE_LENGTH) {
    errors.origin = `size must be between 0 and ${MAX_PLACE_LENGTH}`
  }

  if (destination === '') {
    errors.destination = 'must not be blank'
  } else if (destination.length > MAX_PLACE_LENGTH) {
    errors.destination = `size must be between 0 and ${MAX_PLACE_LENGTH}`
  } else if (origin !== '' && origin.toLowerCase() === destination.toLowerCase()) {
    errors.destination = 'must be different from the origin'
  }

  const departure = toEpochMinutes(values.departureDateTime)
  if (departure === null) {
    errors.departureDateTime = 'must not be null'
  }

  const duration = Number(values.durationMinutes)
  const durationIsWholeNumber = values.durationMinutes.trim() !== '' && Number.isInteger(duration)
  // Only a valid duration gives a meaningful arrival time for the return check below.
  const durationValid = durationIsWholeNumber && duration >= MIN_DURATION && duration <= MAX_DURATION
  if (!durationIsWholeNumber) {
    errors.durationMinutes = 'must be a whole number of minutes'
  } else if (!durationValid) {
    errors.durationMinutes = `must be between ${MIN_DURATION} and ${MAX_DURATION}`
  }

  if (values.tripType === 'ROUND_TRIP') {
    const returnDeparture = toEpochMinutes(values.returnDepartureDateTime)
    if (returnDeparture === null) {
      errors.returnDepartureDateTime = 'is required for a round trip'
    } else if (departure !== null && durationValid && returnDeparture <= departure + duration) {
      errors.returnDepartureDateTime = 'must be after the arrival of the outbound flight'
    }
  }

  return errors
}

/** Builds the request from values that passed `validateFlightForm`. */
export function toFlightRequest(values: FlightFormValues): FlightRequest {
  return {
    flightNumber: values.flightNumber.trim().toUpperCase(),
    origin: values.origin.trim(),
    destination: values.destination.trim(),
    departureDateTime: fromDateTimeInput(values.departureDateTime) ?? '',
    returnDepartureDateTime:
      values.tripType === 'ROUND_TRIP' ? fromDateTimeInput(values.returnDepartureDateTime) : null,
    durationMinutes: Number(values.durationMinutes),
    tripType: values.tripType,
  }
}
