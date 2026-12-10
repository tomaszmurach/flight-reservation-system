import { useCallback, useMemo, useState, type FormEvent } from 'react'
import { ApiError } from '../../api/client'
import { flightsApi } from '../../api/flights'
import { reservationsApi } from '../../api/reservations'
import type { Flight, Passenger, Reservation } from '../../api/types'
import { Button } from '../../components/Button'
import { ErrorAlert } from '../../components/ErrorAlert'
import { LoadingState } from '../../components/Feedback'
import { FormField } from '../../components/FormField'
import { Modal } from '../../components/Modal'
import { SeatMap } from '../../components/SeatMap'
import { fieldErrorId, inputClass } from '../../components/styles'
import { useApiData } from '../../hooks/useApiData'
import { useFormErrors } from '../../hooks/useFormErrors'
import { flightLabel } from '../../utils/format'
import { blockedSeats, CABIN_SEAT_COUNT, isFullyBooked } from '../../utils/seats'

interface ReservationFormModalProps {
  /** The reservation to edit; omit to create a new one. */
  reservation?: Reservation
  flights: Flight[]
  passengers: Passenger[]
  onClose: () => void
  onSaved: (reservation: Reservation) => void
}

type Field = 'flightId' | 'passengerId' | 'seatNumber'

const FORM_FIELDS: readonly Field[] = ['flightId', 'passengerId', 'seatNumber']

export function ReservationFormModal({ reservation, flights, passengers, onClose, onSaved }: ReservationFormModalProps) {
  const [flightId, setFlightId] = useState(reservation ? String(reservation.flightId) : '')
  const [passengerId, setPassengerId] = useState(reservation ? String(reservation.passengerId) : '')
  const [seatNumber, setSeatNumber] = useState<string | null>(reservation?.seatNumber ?? null)
  const [submitting, setSubmitting] = useState(false)
  const { fieldErrors, setFieldErrors, submitError, clearField, reset, fail } = useFormErrors<Field>()

  const seatsLoader = useCallback(
    (signal: AbortSignal) => flightsApi.seats(Number(flightId), signal),
    [flightId],
  )
  const seatsData = useApiData(flightId === '' ? null : seatsLoader)
  // Only a map that was loaded for the selected flight and is still valid; never one hidden behind an error.
  const seats = seatsData.loading || seatsData.error !== undefined ? undefined : seatsData.data

  // While the reservation stays on its own flight, its current seat is free to keep.
  const ownSeat = reservation && String(reservation.flightId) === flightId ? reservation.seatNumber : null
  const blocked = useMemo(() => blockedSeats(seats?.reservedSeats ?? [], ownSeat), [seats, ownSeat])

  const close = () => {
    if (!submitting) {
      onClose()
    }
  }

  const changeFlight = (value: string) => {
    setFlightId(value)
    setSeatNumber(reservation && String(reservation.flightId) === value ? reservation.seatNumber : null)
    clearField('flightId')
    clearField('seatNumber')
  }

  const selectSeat = (seat: string) => {
    setSeatNumber(seat)
    clearField('seatNumber')
  }

  const submit = async (event: FormEvent) => {
    event.preventDefault()
    if (submitting) {
      return
    }
    reset()
    const errors: Partial<Record<Field, string>> = {}
    if (flightId === '') errors.flightId = 'Select a flight'
    if (passengerId === '') errors.passengerId = 'Select a passenger'
    if (seatNumber === null) errors.seatNumber = 'Select a seat on the seat map'
    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors)
      return
    }
    setSubmitting(true)
    try {
      const request = { flightId: Number(flightId), passengerId: Number(passengerId), seatNumber: seatNumber ?? '' }
      const saved = reservation
        ? await reservationsApi.update(reservation.id, request)
        : await reservationsApi.create(request)
      onSaved(saved)
    } catch (error) {
      fail(error)
      setSubmitting(false)
      if (error instanceof ApiError && error.isType('seat-already-reserved')) {
        // Someone else took the seat in the meantime: refresh the map and let the user pick again.
        setSeatNumber(null)
        seatsData.reload()
      }
    }
  }

  const selectedFlight = flights.find((flight) => String(flight.id) === flightId)

  return (
    <Modal
      title={reservation ? `Edit reservation ${reservation.reservationNumber}` : 'New reservation'}
      onClose={close}
      size="xl"
      footer={
        <>
          <Button variant="secondary" onClick={close} disabled={submitting}>
            Cancel
          </Button>
          <Button type="submit" form="reservation-form" disabled={submitting}>
            {submitting ? 'Saving…' : reservation ? 'Save changes' : 'Create reservation'}
          </Button>
        </>
      }
    >
      <form id="reservation-form" onSubmit={submit} noValidate className="space-y-4">
        <ErrorAlert error={submitError} formFields={FORM_FIELDS} />

        <div className="grid gap-6 md:grid-cols-[minmax(0,1fr)_auto]">
          <div className="space-y-4">
            <FormField id="reservation-flight" label="Flight" error={fieldErrors.flightId}>
              <select
                id="reservation-flight"
                className={inputClass(fieldErrors.flightId !== undefined)}
                value={flightId}
                onChange={(event) => changeFlight(event.target.value)}
                aria-invalid={fieldErrors.flightId !== undefined}
                aria-describedby={fieldErrors.flightId ? fieldErrorId('reservation-flight') : undefined}
              >
                <option value="">Select a flight…</option>
                {flights.map((flight) => {
                  const full = isFullyBooked(flight)
                  // A full flight stays selectable for a reservation that already holds one of its seats.
                  const unavailable = flight.departed || (full && reservation?.flightId !== flight.id)
                  return (
                    <option key={flight.id} value={flight.id} disabled={unavailable}>
                      {flightLabel(flight)}
                      {flight.departed
                        ? ' (departed)'
                        : full
                          ? ` (full — ${CABIN_SEAT_COUNT}/${CABIN_SEAT_COUNT})`
                          : ''}
                    </option>
                  )
                })}
              </select>
            </FormField>

            <FormField id="reservation-passenger" label="Passenger" error={fieldErrors.passengerId}>
              <select
                id="reservation-passenger"
                className={inputClass(fieldErrors.passengerId !== undefined)}
                value={passengerId}
                onChange={(event) => {
                  setPassengerId(event.target.value)
                  clearField('passengerId')
                }}
                aria-invalid={fieldErrors.passengerId !== undefined}
                aria-describedby={fieldErrors.passengerId ? fieldErrorId('reservation-passenger') : undefined}
              >
                <option value="">Select a passenger…</option>
                {passengers.map((passenger) => (
                  <option key={passenger.id} value={passenger.id}>
                    {passenger.firstName} {passenger.lastName} ({passenger.email})
                  </option>
                ))}
              </select>
            </FormField>

            <dl className="grid grid-cols-2 gap-3 rounded-lg bg-slate-50 p-4 text-sm">
              <div>
                <dt className="text-xs font-medium text-slate-500">Selected seat</dt>
                <dd className="mt-0.5 font-mono text-lg font-semibold text-slate-900">{seatNumber ?? '—'}</dd>
              </div>
              {reservation && (
                <div>
                  <dt className="text-xs font-medium text-slate-500">Current seat</dt>
                  <dd className="mt-0.5 font-mono text-lg font-semibold text-slate-900">
                    {reservation.seatNumber}
                    <span className="ml-1 font-sans text-xs font-normal text-slate-500">
                      on {reservation.flightNumber}
                    </span>
                  </dd>
                </div>
              )}
              {seats && (
                <div className="col-span-2 text-slate-600">
                  {seats.availableSeatsCount} of {seats.rows.length * seats.columns.length} seats available on{' '}
                  {selectedFlight?.flightNumber}
                </div>
              )}
            </dl>
            {fieldErrors.seatNumber && (
              <p id={fieldErrorId('reservation-seat')} className="text-xs text-red-600">
                Seat: {fieldErrors.seatNumber}
              </p>
            )}
          </div>

          <div>
            <p className="mb-2 text-sm font-medium text-slate-700">Seat map</p>
            {flightId === '' && (
              <div className="flex h-48 w-72 items-center justify-center rounded-lg border border-dashed border-slate-300 text-sm text-slate-500">
                Select a flight to see its seats
              </div>
            )}
            {flightId !== '' && seatsData.error !== undefined && <ErrorAlert error={seatsData.error} />}
            {flightId !== '' && seatsData.loading && <LoadingState label="Loading seat map…" />}
            {seats && (
              <SeatMap
                rows={seats.rows}
                columns={seats.columns}
                blocked={blocked}
                selected={seatNumber}
                current={ownSeat}
                onSelect={selectSeat}
              />
            )}
          </div>
        </div>
      </form>
    </Modal>
  )
}
