import { useCallback, useState } from 'react'
import { flightsApi } from '../../api/flights'
import type { Flight, TripType } from '../../api/types'
import { Button } from '../../components/Button'
import { ConfirmDialog } from '../../components/ConfirmDialog'
import { ErrorAlert } from '../../components/ErrorAlert'
import { EmptyState, LoadingState, PageHeader, Panel } from '../../components/Feedback'
import { FilterInput } from '../../components/FilterInput'
import { StatusBadge } from '../../components/StatusBadge'
import { inputClass, tableCellClass, tableHeadClass } from '../../components/styles'
import { useToast } from '../../components/toast/ToastContext'
import { useApiData } from '../../hooks/useApiData'
import { useDebouncedValue } from '../../hooks/useDebouncedValue'
import { formatDateTime, formatDuration } from '../../utils/format'
import { CABIN_SEAT_COUNT, isFullyBooked } from '../../utils/seats'
import { FlightFormModal } from './FlightFormModal'
import { FlightSeatsModal } from './FlightSeatsModal'

type Dialog =
  | { kind: 'create' }
  | { kind: 'edit'; flight: Flight }
  | { kind: 'seats'; flight: Flight }
  | { kind: 'delete'; flight: Flight }

export function FlightsPage() {
  const toast = useToast()
  const [origin, setOrigin] = useState('')
  const [destination, setDestination] = useState('')
  const [tripType, setTripType] = useState<TripType | ''>('')
  const [dialog, setDialog] = useState<Dialog | null>(null)
  const [deleting, setDeleting] = useState(false)

  const debouncedOrigin = useDebouncedValue(origin)
  const debouncedDestination = useDebouncedValue(destination)
  const loader = useCallback(
    (signal: AbortSignal) =>
      flightsApi.list({ origin: debouncedOrigin, destination: debouncedDestination, tripType }, signal),
    [debouncedOrigin, debouncedDestination, tripType],
  )
  const { data: flights, error, loading, reload } = useApiData(loader)
  const hasFilters = origin !== '' || destination !== '' || tripType !== ''

  const closeDialog = useCallback(() => setDialog(null), [])

  const onSaved = (flight: Flight, created: boolean) => {
    setDialog(null)
    toast.success(`Flight ${flight.flightNumber} has been ${created ? 'created' : 'updated'}.`)
    reload()
  }

  const confirmDelete = async (flight: Flight) => {
    if (deleting) {
      return
    }
    setDeleting(true)
    try {
      await flightsApi.remove(flight.id)
      toast.success(`Flight ${flight.flightNumber} has been deleted.`)
    } catch (deleteError) {
      toast.error(deleteError)
    } finally {
      setDeleting(false)
      setDialog(null)
      reload()
    }
  }

  return (
    <>
      <PageHeader
        title="Flights"
        description="Every flight has a cabin of 20 rows with seats A–F. Departed flights can no longer be edited."
        action={<Button onClick={() => setDialog({ kind: 'create' })}>New flight</Button>}
      />

      <Panel>
        <div className="flex flex-wrap items-end gap-3 border-b border-slate-200 p-4">
          <FilterInput label="Origin" value={origin} onChange={setOrigin} placeholder="e.g. Warsaw" />
          <FilterInput label="Destination" value={destination} onChange={setDestination} placeholder="e.g. London" />
          <div className="w-40">
            <label htmlFor="filter-trip-type" className="mb-1 block text-xs font-medium text-slate-600">
              Trip type
            </label>
            <select
              id="filter-trip-type"
              className={inputClass(false)}
              value={tripType}
              onChange={(event) => setTripType(event.target.value as TripType | '')}
            >
              <option value="">All</option>
              <option value="ONE_WAY">One way</option>
              <option value="ROUND_TRIP">Round trip</option>
            </select>
          </div>
          {hasFilters && (
            <Button
              variant="ghost"
              onClick={() => {
                setOrigin('')
                setDestination('')
                setTripType('')
              }}
            >
              Clear filters
            </Button>
          )}
        </div>

        {error !== undefined && (
          <div className="p-4">
            <ErrorAlert error={error} />
          </div>
        )}
        {loading && !flights && <LoadingState />}
        {flights && flights.length === 0 && (
          <EmptyState title="No flights found">
            {hasFilters ? 'Try different filters.' : 'Create the first flight to get started.'}
          </EmptyState>
        )}
        {flights && flights.length > 0 && (
          <div className={`overflow-x-auto transition-opacity ${loading ? 'opacity-60' : ''}`}>
            <table className="min-w-full divide-y divide-slate-200">
              <thead className="bg-slate-50">
                <tr>
                  <th className={tableHeadClass}>Flight</th>
                  <th className={tableHeadClass}>Route</th>
                  <th className={tableHeadClass}>Departure</th>
                  <th className={tableHeadClass}>Duration</th>
                  <th className={tableHeadClass}>Reserved</th>
                  <th className={tableHeadClass}>Status</th>
                  <th className={`${tableHeadClass} text-right`}>Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {flights.map((flight) => (
                  <tr key={flight.id} className="hover:bg-slate-50">
                    <td className={tableCellClass}>
                      <div className="font-mono font-semibold text-slate-900">{flight.flightNumber}</div>
                      <div className="text-xs text-slate-500">
                        {flight.tripType === 'ROUND_TRIP' ? 'Round trip' : 'One way'}
                      </div>
                    </td>
                    <td className={tableCellClass}>
                      {flight.origin} → {flight.destination}
                    </td>
                    <td className={`${tableCellClass} whitespace-nowrap`}>
                      <div>{formatDateTime(flight.departureDateTime)}</div>
                      {flight.returnDepartureDateTime && (
                        <div className="text-xs text-slate-500">
                          Return {formatDateTime(flight.returnDepartureDateTime)}
                        </div>
                      )}
                    </td>
                    <td className={tableCellClass}>{formatDuration(flight.durationMinutes)}</td>
                    <td className={`${tableCellClass} whitespace-nowrap`}>
                      <span
                        className={flight.reservedSeats.length === 0 ? 'text-slate-400' : undefined}
                        title={
                          flight.reservedSeats.length > 0 && !isFullyBooked(flight)
                            ? flight.reservedSeats.join(', ')
                            : undefined
                        }
                      >
                        {flight.reservedSeats.length} / {CABIN_SEAT_COUNT}
                      </span>
                      {isFullyBooked(flight) && (
                        <span className="ml-2 inline-flex items-center rounded-full bg-red-100 px-2 py-0.5 text-xs font-semibold text-red-700">
                          Full
                        </span>
                      )}
                    </td>
                    <td className={tableCellClass}>
                      <StatusBadge departed={flight.departed} />
                    </td>
                    <td className={`${tableCellClass} whitespace-nowrap text-right`}>
                      <div className="inline-flex gap-1.5">
                        <Button size="sm" variant="secondary" onClick={() => setDialog({ kind: 'seats', flight })}>
                          Seats
                        </Button>
                        <Button
                          size="sm"
                          variant="secondary"
                          disabled={flight.departed}
                          title={flight.departed ? 'A departed flight can no longer be edited' : undefined}
                          onClick={() => setDialog({ kind: 'edit', flight })}
                        >
                          Edit
                        </Button>
                        <Button size="sm" variant="secondary" onClick={() => setDialog({ kind: 'delete', flight })}>
                          Delete
                        </Button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Panel>

      {dialog?.kind === 'create' && (
        <FlightFormModal onClose={closeDialog} onSaved={(flight) => onSaved(flight, true)} />
      )}
      {dialog?.kind === 'edit' && (
        <FlightFormModal flight={dialog.flight} onClose={closeDialog} onSaved={(flight) => onSaved(flight, false)} />
      )}
      {dialog?.kind === 'seats' && <FlightSeatsModal flight={dialog.flight} onClose={closeDialog} />}
      {dialog?.kind === 'delete' && (
        <ConfirmDialog
          title={`Delete flight ${dialog.flight.flightNumber}?`}
          confirmLabel="Delete flight"
          busy={deleting}
          onConfirm={() => confirmDelete(dialog.flight)}
          onCancel={closeDialog}
        >
          <p>
            {dialog.flight.origin} → {dialog.flight.destination}, departing{' '}
            {formatDateTime(dialog.flight.departureDateTime)}. This cannot be undone.
          </p>
          {dialog.flight.reservedSeats.length > 0 && (
            <p className="rounded-md border border-amber-200 bg-amber-50 px-3 py-2 text-amber-900">
              This flight has {dialog.flight.reservedSeats.length}{' '}
              {dialog.flight.reservedSeats.length === 1 ? 'reservation' : 'reservations'}. The server will refuse
              to delete it until {dialog.flight.reservedSeats.length === 1 ? 'it is' : 'they are'} cancelled.
            </p>
          )}
        </ConfirmDialog>
      )}
    </>
  )
}
