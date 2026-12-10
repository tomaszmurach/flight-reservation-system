import { Fragment } from 'react'
import { splitAtAisle } from '../utils/seats'

interface SeatMapProps {
  rows: number[]
  columns: string[]
  /** Seats that are taken and cannot be chosen. */
  blocked: Set<string>
  /** The chosen seat; omit for a read-only map. */
  selected?: string | null
  /** The seat the edited reservation holds today. */
  current?: string | null
  onSelect?: (seat: string) => void
}

type SeatState = 'blocked' | 'selected' | 'current' | 'free'

const SEAT_CLASSES: Record<SeatState, string> = {
  blocked: 'cursor-not-allowed border-slate-300 bg-slate-200 text-slate-400 line-through',
  selected: 'border-indigo-600 bg-indigo-600 text-white shadow',
  current: 'border-amber-400 bg-amber-50 text-amber-800 ring-2 ring-amber-300',
  free: 'border-emerald-300 bg-white text-emerald-800',
}

const SEAT_LABELS: Record<SeatState, string> = {
  blocked: 'reserved',
  selected: 'selected',
  current: 'current seat',
  free: 'available',
}

/** Cabin map: one row per seat row, columns split by an aisle (`A B C | D E F`). */
export function SeatMap({ rows, columns, blocked, selected = null, current = null, onSelect }: SeatMapProps) {
  const interactive = onSelect !== undefined
  const [left, right] = splitAtAisle(columns)
  const stateOf = (seat: string): SeatState => {
    if (seat === selected) return 'selected'
    if (blocked.has(seat)) return 'blocked'
    if (seat === current) return 'current'
    return 'free'
  }

  const renderSeat = (row: number, column: string) => {
    const seat = `${row}${column}`
    const state = stateOf(seat)
    const className =
      'flex size-8 items-center justify-center rounded-md border text-[11px] font-semibold transition-colors sm:size-9 ' +
      SEAT_CLASSES[state]
    if (!interactive) {
      return (
        <div key={seat} className={className} title={`Seat ${seat}: ${SEAT_LABELS[state]}`}>
          {column}
        </div>
      )
    }
    return (
      <button
        key={seat}
        type="button"
        disabled={state === 'blocked'}
        onClick={() => onSelect(seat)}
        aria-label={`Seat ${seat}, ${SEAT_LABELS[state]}`}
        aria-pressed={state === 'selected'}
        title={`Seat ${seat}: ${SEAT_LABELS[state]}`}
        className={`${className} ${state === 'free' ? 'hover:border-indigo-400 hover:bg-indigo-50' : ''}`}
      >
        {column}
      </button>
    )
  }

  return (
    <div>
      {/* A stable gutter keeps the vertical scrollbar out of the content width, so the F column is never clipped. */}
      <div className="max-h-[26rem] overflow-y-auto rounded-lg border border-slate-200 bg-slate-50 p-3 [scrollbar-gutter:stable]">
        <div
          className="mx-auto grid w-max items-center gap-1.5"
          style={{ gridTemplateColumns: `2rem repeat(${left.length}, auto) 1.5rem repeat(${right.length}, auto)` }}
        >
          <span />
          {left.map((column) => (
            <span key={column} className="text-center text-xs font-semibold text-slate-500">
              {column}
            </span>
          ))}
          <span />
          {right.map((column) => (
            <span key={column} className="text-center text-xs font-semibold text-slate-500">
              {column}
            </span>
          ))}
          {rows.map((row) => (
            <Fragment key={row}>
              <span className="text-right text-xs font-medium text-slate-500">{row}</span>
              {left.map((column) => renderSeat(row, column))}
              <span aria-hidden="true" className="h-full border-x border-dashed border-slate-200" />
              {right.map((column) => renderSeat(row, column))}
            </Fragment>
          ))}
        </div>
      </div>
      <ul className="mt-3 flex flex-wrap gap-x-4 gap-y-1 text-xs text-slate-600">
        <Legend className={SEAT_CLASSES.free} label="Available" />
        <Legend className={SEAT_CLASSES.blocked} label="Reserved" />
        {interactive && <Legend className={SEAT_CLASSES.selected} label="Selected" />}
        {current !== null && <Legend className={SEAT_CLASSES.current} label="Current seat" />}
      </ul>
    </div>
  )
}

function Legend({ className, label }: { className: string; label: string }) {
  return (
    <li className="flex items-center gap-1.5">
      <span className={`inline-block size-3.5 rounded border ${className}`} />
      {label}
    </li>
  )
}
