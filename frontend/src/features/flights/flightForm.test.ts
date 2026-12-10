import { describe, expect, it } from 'vitest'
import type { Flight } from '../../api/types'
import { toFlightFormValues, toFlightRequest, validateFlightForm, type FlightFormValues } from './flightForm'

const validOneWay: FlightFormValues = {
  flightNumber: ' lo381 ',
  origin: ' Warsaw (WAW) ',
  destination: 'London (LHR)',
  departureDateTime: '2027-06-20T08:30',
  returnDepartureDateTime: '2027-06-30T10:00',
  durationMinutes: '165',
  tripType: 'ONE_WAY',
}

const roundTrip = (returnDepartureDateTime: string): FlightFormValues => ({
  ...validOneWay,
  tripType: 'ROUND_TRIP',
  returnDepartureDateTime,
})

describe('validateFlightForm', () => {
  it('accepts a valid one-way flight', () => {
    expect(validateFlightForm(validOneWay)).toEqual({})
  })

  it('reports blank required fields', () => {
    const errors = validateFlightForm({
      ...validOneWay,
      flightNumber: ' ',
      origin: '',
      destination: '',
      departureDateTime: '',
      durationMinutes: '',
    })

    expect(Object.keys(errors).sort()).toEqual([
      'departureDateTime',
      'destination',
      'durationMinutes',
      'flightNumber',
      'origin',
    ])
  })

  it('rejects an invalid flight number', () => {
    expect(validateFlightForm({ ...validOneWay, flightNumber: 'LO-381' }).flightNumber).toBe(
      'must consist of 2 to 10 letters or digits',
    )
  })

  it('rejects the same origin and destination regardless of case', () => {
    expect(validateFlightForm({ ...validOneWay, destination: 'warsaw (waw)' }).destination).toBe(
      'must be different from the origin',
    )
  })

  it.each(['14', '1441', '90.5'])('rejects the duration %s', (durationMinutes) => {
    expect(validateFlightForm({ ...validOneWay, durationMinutes }).durationMinutes).toBeDefined()
  })

  it('requires a return departure for a round trip', () => {
    expect(validateFlightForm(roundTrip('')).returnDepartureDateTime).toBe('is required for a round trip')
  })

  it('requires the return departure to be after the outbound arrival', () => {
    // Departs 08:30 and lands 11:15 (165 minutes).
    expect(validateFlightForm(roundTrip('2027-06-20T11:15')).returnDepartureDateTime).toBe(
      'must be after the arrival of the outbound flight',
    )
    expect(validateFlightForm(roundTrip('2027-06-20T11:16'))).toEqual({})
  })

  it('reports only the duration when it is out of range, not a follow-up error on the return departure', () => {
    // With 5000 minutes the outbound flight would land after the return departure; that must not be reported.
    const errors = validateFlightForm({ ...roundTrip('2027-06-21T10:00'), durationMinutes: '5000' })

    expect(errors).toEqual({ durationMinutes: 'must be between 15 and 1440' })
  })
})

describe('toFlightRequest', () => {
  it('normalises the input and drops the return departure of a one-way flight', () => {
    expect(toFlightRequest(validOneWay)).toEqual({
      flightNumber: 'LO381',
      origin: 'Warsaw (WAW)',
      destination: 'London (LHR)',
      departureDateTime: '2027-06-20T08:30:00',
      returnDepartureDateTime: null,
      durationMinutes: 165,
      tripType: 'ONE_WAY',
    })
  })

  it('keeps the return departure of a round trip', () => {
    expect(toFlightRequest(roundTrip('2027-06-30T10:00')).returnDepartureDateTime).toBe('2027-06-30T10:00:00')
  })
})

describe('toFlightFormValues', () => {
  it('turns a flight into editable values', () => {
    const flight: Flight = {
      id: 3,
      flightNumber: 'LO27',
      origin: 'Warsaw (WAW)',
      destination: 'New York (JFK)',
      departureDateTime: '2027-07-10T16:05:00',
      returnDepartureDateTime: '2027-07-24T18:40:00',
      durationMinutes: 590,
      tripType: 'ROUND_TRIP',
      departed: false,
      reservedSeats: ['3C'],
    }

    expect(toFlightFormValues(flight)).toEqual({
      flightNumber: 'LO27',
      origin: 'Warsaw (WAW)',
      destination: 'New York (JFK)',
      departureDateTime: '2027-07-10T16:05',
      returnDepartureDateTime: '2027-07-24T18:40',
      durationMinutes: '590',
      tripType: 'ROUND_TRIP',
    })
  })
})
