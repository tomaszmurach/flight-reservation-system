import type { Passenger, PassengerRequest } from '../../api/types'

export type PassengerFormValues = PassengerRequest

export type PassengerFormErrors = Partial<Record<keyof PassengerFormValues, string>>

export const PASSENGER_FORM_FIELDS: readonly (keyof PassengerFormValues)[] = [
  'firstName',
  'lastName',
  'email',
  'phoneNumber',
]

export const EMPTY_PASSENGER_FORM: PassengerFormValues = { firstName: '', lastName: '', email: '', phoneNumber: '' }

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+$/
const PHONE_NUMBER_PATTERN = /^(?=(?:\D*\d){7,15}\D*$)\+?[0-9\s\-()]{7,20}$/

export function toPassengerFormValues(passenger: Passenger): PassengerFormValues {
  const { firstName, lastName, email, phoneNumber } = passenger
  return { firstName, lastName, email, phoneNumber }
}

function validateName(value: string): string | undefined {
  if (value === '') {
    return 'must not be blank'
  }
  return value.length < 2 || value.length > 100 ? 'size must be between 2 and 100' : undefined
}

/** Mirrors the API's rules so most mistakes are caught before a request; the API stays the source of truth. */
export function validatePassengerForm(values: PassengerFormValues): PassengerFormErrors {
  const request = toPassengerRequest(values)
  const errors: PassengerFormErrors = {
    firstName: validateName(request.firstName),
    lastName: validateName(request.lastName),
  }

  if (request.email === '') {
    errors.email = 'must not be blank'
  } else if (request.email.length > 255) {
    errors.email = 'size must be between 0 and 255'
  } else if (!EMAIL_PATTERN.test(request.email)) {
    errors.email = 'must be a well-formed email address'
  }

  if (request.phoneNumber === '') {
    errors.phoneNumber = 'must not be blank'
  } else if (!PHONE_NUMBER_PATTERN.test(request.phoneNumber)) {
    errors.phoneNumber = "must contain 7 to 15 digits and only digits, spaces, '+', '-', '(' or ')'"
  }

  return Object.fromEntries(Object.entries(errors).filter(([, message]) => message !== undefined))
}

/** Applies the same normalisation as the API: trimmed fields and a lower-case e-mail. */
export function toPassengerRequest(values: PassengerFormValues): PassengerRequest {
  return {
    firstName: values.firstName.trim(),
    lastName: values.lastName.trim(),
    email: values.email.trim().toLowerCase(),
    phoneNumber: values.phoneNumber.trim(),
  }
}
