import { useState, type FormEvent } from 'react'
import { flightsApi } from '../../api/flights'
import type { Flight, TripType } from '../../api/types'
import { Button } from '../../components/Button'
import { ErrorAlert } from '../../components/ErrorAlert'
import { FormField } from '../../components/FormField'
import { Modal } from '../../components/Modal'
import { fieldErrorId, inputClass } from '../../components/styles'
import { useFormErrors } from '../../hooks/useFormErrors'
import {
  EMPTY_FLIGHT_FORM,
  FLIGHT_FORM_FIELDS,
  toFlightFormValues,
  toFlightRequest,
  validateFlightForm,
  type FlightFormValues,
} from './flightForm'

interface FlightFormModalProps {
  /** The flight to edit; omit to create a new one. */
  flight?: Flight
  onClose: () => void
  onSaved: (flight: Flight) => void
}

const TRIP_TYPES: { value: TripType; label: string }[] = [
  { value: 'ONE_WAY', label: 'One way' },
  { value: 'ROUND_TRIP', label: 'Round trip' },
]

export function FlightFormModal({ flight, onClose, onSaved }: FlightFormModalProps) {
  const [values, setValues] = useState<FlightFormValues>(() =>
    flight ? toFlightFormValues(flight) : EMPTY_FLIGHT_FORM,
  )
  const [submitting, setSubmitting] = useState(false)
  const { fieldErrors, setFieldErrors, submitError, clearField, reset, fail } = useFormErrors<keyof FlightFormValues>()

  const update = <K extends keyof FlightFormValues>(field: K, value: FlightFormValues[K]) => {
    setValues((current) => ({ ...current, [field]: value }))
    clearField(field)
    if (field === 'tripType') {
      clearField('returnDepartureDateTime')
    }
  }

  const close = () => {
    if (!submitting) {
      onClose()
    }
  }

  const submit = async (event: FormEvent) => {
    event.preventDefault()
    if (submitting) {
      return
    }
    reset()
    const errors = validateFlightForm(values)
    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors)
      return
    }
    setSubmitting(true)
    try {
      const request = toFlightRequest(values)
      const saved = flight ? await flightsApi.update(flight.id, request) : await flightsApi.create(request)
      onSaved(saved)
    } catch (error) {
      fail(error)
      setSubmitting(false)
    }
  }

  const textField = (field: Exclude<keyof FlightFormValues, 'tripType'>, label: string, props: { placeholder?: string; hint?: string }) => {
    const id = `flight-${field}`
    return (
      <FormField id={id} label={label} error={fieldErrors[field]} hint={props.hint}>
        <input
          id={id}
          className={inputClass(fieldErrors[field] !== undefined)}
          value={values[field]}
          placeholder={props.placeholder}
          onChange={(event) => update(field, event.target.value)}
          aria-invalid={fieldErrors[field] !== undefined}
          aria-describedby={fieldErrors[field] ? fieldErrorId(id) : undefined}
        />
      </FormField>
    )
  }

  const dateField = (field: 'departureDateTime' | 'returnDepartureDateTime', label: string, hint: string) => {
    const id = `flight-${field}`
    return (
      <FormField id={id} label={label} error={fieldErrors[field]} hint={hint}>
        <input
          id={id}
          type="datetime-local"
          className={inputClass(fieldErrors[field] !== undefined)}
          value={values[field]}
          onChange={(event) => update(field, event.target.value)}
          aria-invalid={fieldErrors[field] !== undefined}
          aria-describedby={fieldErrors[field] ? fieldErrorId(id) : undefined}
        />
      </FormField>
    )
  }

  return (
    <Modal
      title={flight ? `Edit flight ${flight.flightNumber}` : 'New flight'}
      onClose={close}
      size="lg"
      footer={
        <>
          <Button variant="secondary" onClick={close} disabled={submitting}>
            Cancel
          </Button>
          <Button type="submit" form="flight-form" disabled={submitting}>
            {submitting ? 'Saving…' : flight ? 'Save changes' : 'Create flight'}
          </Button>
        </>
      }
    >
      <form id="flight-form" onSubmit={submit} noValidate className="space-y-4">
        <ErrorAlert error={submitError} formFields={FLIGHT_FORM_FIELDS} />

        <div className="grid gap-4 sm:grid-cols-2">
          {textField('flightNumber', 'Flight number', { placeholder: 'LO381', hint: '2–10 letters or digits' })}
          <fieldset>
            <legend className="mb-1 block text-sm font-medium text-slate-700">Trip type</legend>
            <div
              className={
                'inline-flex rounded-md shadow-sm ring-1 ' +
                (fieldErrors.tripType !== undefined ? 'ring-red-400' : 'ring-slate-300')
              }
            >
              {TRIP_TYPES.map((option) => (
                <label
                  key={option.value}
                  className={
                    'relative cursor-pointer px-4 py-2 text-sm font-medium first:rounded-l-md last:rounded-r-md ' +
                    'has-[:focus-visible]:z-10 has-[:focus-visible]:ring-2 has-[:focus-visible]:ring-indigo-400 ' +
                    'has-[:focus-visible]:ring-offset-1 ' +
                    (values.tripType === option.value
                      ? 'bg-indigo-600 text-white'
                      : 'bg-white text-slate-700 hover:bg-slate-50')
                  }
                >
                  <input
                    type="radio"
                    name="tripType"
                    value={option.value}
                    checked={values.tripType === option.value}
                    onChange={() => update('tripType', option.value)}
                    className="sr-only"
                    aria-invalid={fieldErrors.tripType !== undefined}
                    aria-describedby={fieldErrors.tripType ? fieldErrorId('flight-tripType') : undefined}
                  />
                  {option.label}
                </label>
              ))}
            </div>
            {fieldErrors.tripType && (
              <p id={fieldErrorId('flight-tripType')} className="mt-1 text-xs text-red-600">
                {fieldErrors.tripType}
              </p>
            )}
          </fieldset>
          {textField('origin', 'Origin', { placeholder: 'Warsaw (WAW)' })}
          {textField('destination', 'Destination', { placeholder: 'London (LHR)' })}
          {dateField(
            'departureDateTime',
            'Departure',
            'Local time (Europe/Warsaw). A past date creates a departed flight.',
          )}
          {textField('durationMinutes', 'Duration (minutes)', { placeholder: '165', hint: 'Between 15 and 1440' })}
          {values.tripType === 'ROUND_TRIP' &&
            dateField(
              'returnDepartureDateTime',
              'Return departure',
              'Local time (Europe/Warsaw). Must be after the outbound arrival.',
            )}
        </div>
      </form>
    </Modal>
  )
}
