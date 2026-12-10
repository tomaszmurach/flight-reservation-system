import { useCallback, useMemo } from 'react'
import { flightsApi } from '../../api/flights'
import type { Flight } from '../../api/types'
import { Button } from '../../components/Button'
import { ErrorAlert } from '../../components/ErrorAlert'
import { LoadingState } from '../../components/Feedback'
import { Modal } from '../../components/Modal'
import { SeatMap } from '../../components/SeatMap'
import { StatusBadge } from '../../components/StatusBadge'
import { useApiData } from '../../hooks/useApiData'
import { formatDateTime } from '../../utils/format'

export function FlightSeatsModal({ flight, onClose }: { flight: Flight; onClose: () => void }) {
  const loader = useCallback((signal: AbortSignal) => flightsApi.seats(flight.id, signal), [flight.id])
  const { data: seats, error, loading } = useApiData(loader)
  const blocked = useMemo(() => new Set(seats?.reservedSeats ?? []), [seats])

  return (
    <Modal
      title={`Cabin of flight ${flight.flightNumber}`}
      onClose={onClose}
      footer={
        <Button variant="secondary" onClick={onClose}>
          Close
        </Button>
      }
    >
      <div className="mb-4 flex flex-wrap items-center justify-between gap-2 text-sm text-slate-600">
        <span>
          {flight.origin} → {flight.destination} · {formatDateTime(flight.departureDateTime)}
        </span>
        <StatusBadge departed={flight.departed} />
      </div>
      <ErrorAlert error={error} />
      {loading && !seats && <LoadingState label="Loading seat map…" />}
      {seats && (
        <>
          <p className="mb-3 text-sm text-slate-700">
            <span className="font-semibold">{seats.availableSeatsCount}</span> of{' '}
            {seats.rows.length * seats.columns.length} seats available
          </p>
          <SeatMap rows={seats.rows} columns={seats.columns} blocked={blocked} />
        </>
      )}
    </Modal>
  )
}
