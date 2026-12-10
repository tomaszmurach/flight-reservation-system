import { describe, expect, it } from 'vitest'
import { ApiError, buildQuery, errorHeading, errorMessage, toApiError } from './client'

describe('toApiError', () => {
  it('parses a conflict problem with its type, title and detail', () => {
    const error = toApiError(409, {
      type: 'urn:pgl:error:seat-already-reserved',
      title: 'Seat Already Reserved',
      status: 409,
      detail: 'Seat 12A is already reserved for flight LO381',
      instance: '/api/v1/reservations',
      timestamp: '2026-12-09T12:49:39.201Z',
    })

    expect(error).toBeInstanceOf(ApiError)
    expect(error.status).toBe(409)
    expect(error.title).toBe('Seat Already Reserved')
    expect(error.detail).toBe('Seat 12A is already reserved for flight LO381')
    expect(error.isType('seat-already-reserved')).toBe(true)
    expect(error.isType('resource-in-use')).toBe(false)
    expect(error.fieldErrors).toEqual({})
  })

  it('keeps the field errors of a validation problem and drops non-string entries', () => {
    const error = toApiError(400, {
      type: 'urn:pgl:error:validation-failed',
      title: 'Validation Failed',
      status: 400,
      detail: 'Request validation failed',
      fieldErrors: { email: 'must be a well-formed email address', broken: 42 },
    })

    expect(error.fieldErrors).toEqual({ email: 'must be a well-formed email address' })
  })

  it('falls back to the HTTP status when the body is not a problem document', () => {
    const error = toApiError(502, null)

    expect(error.status).toBe(502)
    expect(error.title).toBe('Bad Gateway')
    expect(error.detail).toMatch(/backend is unavailable/)
    expect(error.type).toBeUndefined()
  })

  it('uses the title as detail when the problem has no detail', () => {
    const error = toApiError(404, { title: 'Not Found', status: 404 })

    expect(error.detail).toBe('Not Found')
  })
})

describe('buildQuery', () => {
  it('skips empty, blank and missing values and trims the rest', () => {
    expect(buildQuery({ origin: ' warsaw ', destination: '  ', tripType: '', flightId: undefined, x: null })).toBe(
      '?origin=warsaw',
    )
  })

  it('returns an empty string without parameters', () => {
    expect(buildQuery({ search: '' })).toBe('')
  })

  it('encodes special characters', () => {
    expect(buildQuery({ search: 'a&b c' })).toBe('?search=a%26b+c')
  })
})

describe('error presentation', () => {
  it('formats API errors with status and title', () => {
    const error = new ApiError({ status: 409, title: 'Resource In Use', detail: 'Flight 1 has 2 reservations' })

    expect(errorHeading(error)).toBe('409 Resource In Use')
    expect(errorMessage(error)).toBe('Flight 1 has 2 reservations')
  })

  it('omits the status of network errors', () => {
    const error = new ApiError({ status: 0, title: 'Network Error', detail: 'Unavailable' })

    expect(errorHeading(error)).toBe('Network Error')
  })

  it('uses a generic message for unknown errors', () => {
    expect(errorHeading(new TypeError('boom'))).toBe('Error')
    expect(errorMessage(new TypeError('boom'))).toBe('An unexpected error occurred.')
  })
})
