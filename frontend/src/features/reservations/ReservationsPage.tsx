import { useCallback, useState } from 'react'
import { flightsApi } from '../../api/flights'
import { passengersApi } from '../../api/passengers'
import { reservationsApi } from '../../api/reservations'
import type { Reservation } from '../../api/types'
import { Button } from '../../components/Button'
import { ConfirmDialog } from '../../components/ConfirmDialog'
import { ErrorAlert } from '../../components/ErrorAlert'
import { EmptyState, LoadingState, PageHeader, Panel } from '../../components/Feedback'
import { FilterInput } from '../../components/FilterInput'
import { Modal } from '../../components/Modal'
import { Pagination } from '../../components/Pagination'
import { StatusBadge } from '../../components/StatusBadge'
import { inputClass, tableCellClass, tableHeadClass } from '../../components/styles'
import { useToast } from '../../components/toast/ToastContext'
import { MAILPIT_URL } from '../../config'
import { useApiData } from '../../hooks/useApiData'
import { useDebouncedValue } from '../../hooks/useDebouncedValue'
import { flightLabel, formatDateTime } from '../../utils/format'
import { pageOf, paginate, type PageSize } from '../../utils/pagination'
import { ReservationFormModal } from './ReservationFormModal'

type Dialog =
  | { kind: 'create' }
  | { kind: 'edit'; reservation: Reservation }
  | { kind: 'cancel'; reservation: Reservation }

const DEPARTED_HINT = 'The flight has departed, so this reservation can no longer be changed or cancelled'
const LISTS_ERROR_CONTEXT = 'The flights and passengers for the filters and the reservation form could not be loaded.'

const loadAllFlights = (signal: AbortSignal) => flightsApi.list({}, signal)
const loadAllPassengers = (signal: AbortSignal) => passengersApi.list('', signal)

export function ReservationsPage() {
  const toast = useToast()
  const [flightId, setFlightId] = useState('')
  const [passengerId, setPassengerId] = useState('')
  const [reservationNumber, setReservationNumber] = useState('')
  const [dialog, setDialog] = useState<Dialog | null>(null)
  const [cancelling, setCancelling] = useState(false)
  const [created, setCreated] = useState<Reservation | null>(null)
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState<PageSize>(15)
  /** A just-created reservation whose page should be shown once the reloaded list contains it. */
  const [pendingPageOf, setPendingPageOf] = useState<number | null>(null)

  const flightsData = useApiData(loadAllFlights)
  const passengersData = useApiData(loadAllPassengers)
  const flights = flightsData.data ?? []
  const passengers = passengersData.data ?? []
  const listsLoading = flightsData.loading || passengersData.loading
  const listsError = flightsData.error ?? passengersData.error
  const reloadLists = () => {
    flightsData.reload()
    passengersData.reload()
  }

  const debouncedNumber = useDebouncedValue(reservationNumber)
  const loader = useCallback(
    (signal: AbortSignal) =>
      reservationsApi.list({ flightId, passengerId, reservationNumber: debouncedNumber }, signal),
    [flightId, passengerId, debouncedNumber],
  )
  const { data: reservations, error, loading, reload } = useApiData(loader)
  const hasFilters = flightId !== '' || passengerId !== '' || reservationNumber !== ''

  // Page adjustments are derived from freshly loaded data, so they happen during render (no extra effect pass).
  if (reservations && !loading) {
    if (pendingPageOf !== null) {
      const target = pageOf(reservations, pageSize, (reservation) => reservation.id === pendingPageOf)
      setPendingPageOf(null)
      if (target !== null && target !== page) {
        setPage(target)
      }
    } else {
      // Stay within range, e.g. after the only reservation on the last page was cancelled.
      const shown = paginate(reservations, page, pageSize).page
      if (shown !== page) {
        setPage(shown)
      }
    }
  }
  const current = paginate(reservations ?? [], page, pageSize)

  const changeFilter = (apply: () => void) => {
    apply()
    setPage(1)
  }

  const closeDialog = useCallback(() => setDialog(null), [])

  const openForm = (next: Dialog) => {
    // Seat counts and departed flags change over time, so the pickers get fresh lists.
    reloadLists()
    setDialog(next)
  }

  const onCreated = (reservation: Reservation) => {
    setDialog(null)
    setCreated(reservation)
    setPendingPageOf(reservation.id)
    reload()
  }

  const onUpdated = (reservation: Reservation) => {
    setDialog(null)
    toast.success(`Reservation ${reservation.reservationNumber} has been updated.`)
    if (created?.id === reservation.id) {
      // The banner describes the reservation as it was created; it would be out of date now.
      setCreated(null)
    }
    reload()
  }

  const confirmCancel = async (reservation: Reservation) => {
    if (cancelling) {
      return
    }
    setCancelling(true)
    try {
      await reservationsApi.remove(reservation.id)
      toast.success(`Reservation ${reservation.reservationNumber} has been cancelled. Seat ${reservation.seatNumber} is free again.`)
      if (created?.id === reservation.id) {
        setCreated(null)
      }
    } catch (cancelError) {
      toast.error(cancelError)
    } finally {
      setCancelling(false)
      setDialog(null)
      reload()
    }
  }

  return (
    <>
      <PageHeader
        title="Reservations"
        description="Pick a seat on the cabin map. Every new reservation sends a confirmation e-mail to the passenger."
        action={<Button onClick={() => openForm({ kind: 'create' })}>New reservation</Button>}
      />

      {created && (
        <div
          role="status"
          className="mb-6 flex flex-wrap items-start gap-4 rounded-xl border border-emerald-200 bg-emerald-50 px-5 py-4 text-sm text-emerald-900"
        >
          <div className="flex-1">
            <p className="font-semibold">
              Reservation <span className="font-mono">{created.reservationNumber}</span> has been created.
            </p>
            <p className="mt-0.5">
              Seat {created.seatNumber} on {created.flightNumber} ({created.origin} → {created.destination}) for{' '}
              {created.passengerFullName}. A confirmation e-mail is on its way to {created.passengerEmail}.
            </p>
          </div>
          <div className="flex items-center gap-2">
            <a
              href={MAILPIT_URL}
              target="_blank"
              rel="noopener noreferrer"
              className="rounded-md bg-emerald-600 px-3 py-2 text-sm font-semibold text-white shadow-sm hover:bg-emerald-500"
            >
              Open Mailpit
            </a>
            <Button variant="ghost" onClick={() => setCreated(null)} aria-label="Dismiss">
              Dismiss
            </Button>
          </div>
        </div>
      )}

      {listsError !== undefined && dialog === null && (
        <div className="mb-6">
          <ErrorAlert error={listsError} context={LISTS_ERROR_CONTEXT} onRetry={reloadLists} />
        </div>
      )}

      <Panel>
        <div className="flex flex-wrap items-end gap-3 border-b border-slate-200 p-4">
          <div className="w-full sm:w-72">
            <label htmlFor="filter-flight" className="mb-1 block text-xs font-medium text-slate-600">
              Flight
            </label>
            <select
              id="filter-flight"
              className={inputClass(false)}
              value={flightId}
              onChange={(event) => changeFilter(() => setFlightId(event.target.value))}
            >
              <option value="">All flights</option>
              {flights.map((flight) => (
                <option key={flight.id} value={flight.id}>
                  {flightLabel(flight)}
                </option>
              ))}
            </select>
          </div>
          <div className="w-full sm:w-60">
            <label htmlFor="filter-passenger" className="mb-1 block text-xs font-medium text-slate-600">
              Passenger
            </label>
            <select
              id="filter-passenger"
              className={inputClass(false)}
              value={passengerId}
              onChange={(event) => changeFilter(() => setPassengerId(event.target.value))}
            >
              <option value="">All passengers</option>
              {passengers.map((passenger) => (
                <option key={passenger.id} value={passenger.id}>
                  {passenger.firstName} {passenger.lastName}
                </option>
              ))}
            </select>
          </div>
          <FilterInput
            label="Reservation number"
            value={reservationNumber}
            onChange={(value) => changeFilter(() => setReservationNumber(value))}
            placeholder="e.g. PGL-8F3A"
          />
          {hasFilters && (
            <Button
              variant="ghost"
              onClick={() =>
                changeFilter(() => {
                  setFlightId('')
                  setPassengerId('')
                  setReservationNumber('')
                })
              }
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
        {loading && !reservations && <LoadingState />}
        {reservations && reservations.length === 0 && (
          <EmptyState title="No reservations found">
            {hasFilters ? 'Try different filters.' : 'Create the first reservation to get started.'}
          </EmptyState>
        )}
        {reservations && reservations.length > 0 && (
          <>
            <div className={`overflow-x-auto transition-opacity ${loading ? 'opacity-60' : ''}`}>
              <table className="min-w-full divide-y divide-slate-200">
                <thead className="bg-slate-50">
                  <tr>
                    <th className={tableHeadClass}>Reservation</th>
                    <th className={tableHeadClass}>Flight</th>
                    <th className={tableHeadClass}>Departure</th>
                    <th className={tableHeadClass}>Seat</th>
                    <th className={tableHeadClass}>Passenger</th>
                    <th className={tableHeadClass}>Status</th>
                    <th className={`${tableHeadClass} text-right`}>Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {current.items.map((reservation) => {
                    const isNew = reservation.id === created?.id
                    return (
                      <tr key={reservation.id} className={isNew ? 'bg-emerald-50' : 'hover:bg-slate-50'}>
                        <td className={`${tableCellClass} whitespace-nowrap ${isNew ? 'border-l-4 border-emerald-500' : ''}`}>
                          <span className="font-mono font-semibold text-slate-900">{reservation.reservationNumber}</span>
                          {isNew && (
                            <span className="ml-2 rounded-full bg-emerald-600 px-2 py-0.5 text-[10px] font-bold uppercase text-white">
                              New
                            </span>
                          )}
                        </td>
                        <td className={tableCellClass}>
                          <div className="font-mono font-semibold text-slate-900">{reservation.flightNumber}</div>
                          <div className="text-xs text-slate-500">
                            {reservation.origin} → {reservation.destination}
                          </div>
                        </td>
                        <td className={`${tableCellClass} whitespace-nowrap`}>
                          {formatDateTime(reservation.departureDateTime)}
                        </td>
                        <td className={`${tableCellClass} font-mono font-semibold text-slate-900`}>
                          {reservation.seatNumber}
                        </td>
                        <td className={tableCellClass}>
                          <div className="font-medium text-slate-900">{reservation.passengerFullName}</div>
                          <div className="text-xs text-slate-500">{reservation.passengerEmail}</div>
                        </td>
                        <td className={tableCellClass}>
                          <StatusBadge departed={reservation.departed} />
                        </td>
                        <td className={`${tableCellClass} whitespace-nowrap text-right`}>
                          <div className="inline-flex gap-1.5">
                            <Button
                              size="sm"
                              variant="secondary"
                              disabled={reservation.departed}
                              title={reservation.departed ? DEPARTED_HINT : undefined}
                              onClick={() => openForm({ kind: 'edit', reservation })}
                            >
                              Edit
                            </Button>
                            <Button
                              size="sm"
                              variant="secondary"
                              disabled={reservation.departed}
                              title={reservation.departed ? DEPARTED_HINT : undefined}
                              onClick={() => setDialog({ kind: 'cancel', reservation })}
                            >
                              Cancel
                            </Button>
                          </div>
                        </td>
                      </tr>
                    )
                  })}
                </tbody>
              </table>
            </div>
            <Pagination
              page={current}
              pageSize={pageSize}
              onPageChange={setPage}
              onPageSizeChange={(size) => {
                setPageSize(size)
                setPage(1)
              }}
            />
          </>
        )}
      </Panel>

      {(dialog?.kind === 'create' || dialog?.kind === 'edit') &&
        (listsLoading || listsError !== undefined ? (
          <Modal
            title={dialog.kind === 'edit' ? `Edit reservation ${dialog.reservation.reservationNumber}` : 'New reservation'}
            onClose={closeDialog}
            footer={
              <Button variant="secondary" onClick={closeDialog}>
                Close
              </Button>
            }
          >
            {listsLoading ? (
              <LoadingState label="Loading flights and passengers…" />
            ) : (
              <ErrorAlert error={listsError} context={LISTS_ERROR_CONTEXT} onRetry={reloadLists} />
            )}
          </Modal>
        ) : (
          <ReservationFormModal
            reservation={dialog.kind === 'edit' ? dialog.reservation : undefined}
            flights={flights}
            passengers={passengers}
            onClose={closeDialog}
            onSaved={dialog.kind === 'edit' ? onUpdated : onCreated}
          />
        ))}
      {dialog?.kind === 'cancel' && (
        <ConfirmDialog
          title={`Cancel reservation ${dialog.reservation.reservationNumber}?`}
          confirmLabel="Cancel reservation"
          cancelLabel="Keep reservation"
          busy={cancelling}
          onConfirm={() => confirmCancel(dialog.reservation)}
          onCancel={closeDialog}
        >
          <p>
            Seat {dialog.reservation.seatNumber} on flight {dialog.reservation.flightNumber} will be released for{' '}
            {dialog.reservation.passengerFullName}. This cannot be undone.
          </p>
        </ConfirmDialog>
      )}
    </>
  )
}
