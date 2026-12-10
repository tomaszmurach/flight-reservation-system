import { describe, expect, it } from 'vitest'
import { toPassengerRequest, validatePassengerForm, type PassengerFormValues } from './passengerForm'

const valid: PassengerFormValues = {
  firstName: ' Jan ',
  lastName: 'Kowalski',
  email: ' Jan.Kowalski@Example.com ',
  phoneNumber: ' +48 600 123 456 ',
}

describe('validatePassengerForm', () => {
  it('accepts valid input with surrounding whitespace', () => {
    expect(validatePassengerForm(valid)).toEqual({})
  })

  it('reports blank fields', () => {
    expect(validatePassengerForm({ firstName: ' ', lastName: '', email: '', phoneNumber: '' })).toEqual({
      firstName: 'must not be blank',
      lastName: 'must not be blank',
      email: 'must not be blank',
      phoneNumber: 'must not be blank',
    })
  })

  it('rejects one-letter names', () => {
    expect(validatePassengerForm({ ...valid, lastName: 'K' }).lastName).toBe('size must be between 2 and 100')
  })

  it('rejects a malformed e-mail', () => {
    expect(validatePassengerForm({ ...valid, email: 'jan.kowalski' }).email).toBe(
      'must be a well-formed email address',
    )
  })

  it.each(['123456', '+48 600 123 456 789 012', '600-ABC-123'])('rejects the phone number %s', (phoneNumber) => {
    expect(validatePassengerForm({ ...valid, phoneNumber }).phoneNumber).toBeDefined()
  })

  it.each(['1234567', '(22) 123-45-67'])('accepts the phone number %s', (phoneNumber) => {
    expect(validatePassengerForm({ ...valid, phoneNumber }).phoneNumber).toBeUndefined()
  })
})

describe('toPassengerRequest', () => {
  it('trims all fields and lower-cases the e-mail', () => {
    expect(toPassengerRequest(valid)).toEqual({
      firstName: 'Jan',
      lastName: 'Kowalski',
      email: 'jan.kowalski@example.com',
      phoneNumber: '+48 600 123 456',
    })
  })
})
