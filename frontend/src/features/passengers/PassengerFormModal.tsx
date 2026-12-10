import { useState, type FormEvent } from 'react'
import { passengersApi } from '../../api/passengers'
import type { Passenger } from '../../api/types'
import { Button } from '../../components/Button'
import { ErrorAlert } from '../../components/ErrorAlert'
import { FormField } from '../../components/FormField'
import { Modal } from '../../components/Modal'
import { fieldErrorId, inputClass } from '../../components/styles'
import { useFormErrors } from '../../hooks/useFormErrors'
import {
  EMPTY_PASSENGER_FORM,
  PASSENGER_FORM_FIELDS,
  toPassengerFormValues,
  toPassengerRequest,
  validatePassengerForm,
  type PassengerFormValues,
} from './passengerForm'

interface PassengerFormModalProps {
  /** The passenger to edit; omit to create a new one. */
  passenger?: Passenger
  onClose: () => void
  onSaved: (passenger: Passenger) => void
}

const FIELDS: { field: keyof PassengerFormValues; label: string; type: string; placeholder: string; hint?: string }[] = [
  { field: 'firstName', label: 'First name', type: 'text', placeholder: 'Jan' },
  { field: 'lastName', label: 'Last name', type: 'text', placeholder: 'Kowalski' },
  { field: 'email', label: 'E-mail', type: 'email', placeholder: 'jan.kowalski@example.com', hint: 'Must be unique' },
  {
    field: 'phoneNumber',
    label: 'Phone number',
    type: 'tel',
    placeholder: '+48 600 123 456',
    hint: "7–15 digits; spaces, '+', '-' and brackets are allowed",
  },
]

export function PassengerFormModal({ passenger, onClose, onSaved }: PassengerFormModalProps) {
  const [values, setValues] = useState<PassengerFormValues>(() =>
    passenger ? toPassengerFormValues(passenger) : EMPTY_PASSENGER_FORM,
  )
  const [submitting, setSubmitting] = useState(false)
  const { fieldErrors, setFieldErrors, submitError, clearField, reset, fail } =
    useFormErrors<keyof PassengerFormValues>()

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
    const errors = validatePassengerForm(values)
    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors)
      return
    }
    setSubmitting(true)
    try {
      const request = toPassengerRequest(values)
      const saved = passenger
        ? await passengersApi.update(passenger.id, request)
        : await passengersApi.create(request)
      onSaved(saved)
    } catch (error) {
      fail(error)
      setSubmitting(false)
    }
  }

  return (
    <Modal
      title={passenger ? `Edit ${passenger.firstName} ${passenger.lastName}` : 'New passenger'}
      onClose={close}
      footer={
        <>
          <Button variant="secondary" onClick={close} disabled={submitting}>
            Cancel
          </Button>
          <Button type="submit" form="passenger-form" disabled={submitting}>
            {submitting ? 'Saving…' : passenger ? 'Save changes' : 'Create passenger'}
          </Button>
        </>
      }
    >
      <form id="passenger-form" onSubmit={submit} noValidate className="space-y-4">
        <ErrorAlert error={submitError} formFields={PASSENGER_FORM_FIELDS} />
        <div className="grid gap-4 sm:grid-cols-2">
          {FIELDS.map(({ field, label, type, placeholder, hint }) => {
            const id = `passenger-${field}`
            const error = fieldErrors[field]
            return (
              <FormField key={field} id={id} label={label} error={error} hint={hint}>
                <input
                  id={id}
                  type={type}
                  className={inputClass(error !== undefined)}
                  value={values[field]}
                  placeholder={placeholder}
                  onChange={(event) => {
                    setValues((current) => ({ ...current, [field]: event.target.value }))
                    clearField(field)
                  }}
                  aria-invalid={error !== undefined}
                  aria-describedby={error ? fieldErrorId(id) : undefined}
                />
              </FormField>
            )
          })}
        </div>
      </form>
    </Modal>
  )
}
