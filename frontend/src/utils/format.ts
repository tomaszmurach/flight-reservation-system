import type { Flight } from '../api/types'

// The API exchanges `LocalDateTime` values without a zone (Europe/Warsaw by convention). They are formatted as
// plain strings, never through `Date`, so the browser's time zone cannot shift them.

const DATE_TIME_PATTERN = /^(\d{4}-\d{2}-\d{2})T(\d{2}:\d{2})/

/** `2027-06-20T08:30:00` → `2027-06-20 08:30`. */
export function formatDateTime(value: string | null | undefined): string {
  if (!value) {
    return '—'
  }
  const match = DATE_TIME_PATTERN.exec(value)
  return match ? `${match[1]} ${match[2]}` : value
}

/** `165` → `2h 45m`. */
export function formatDuration(minutes: number): string {
  const hours = Math.floor(minutes / 60)
  const rest = minutes % 60
  if (hours === 0) {
    return `${rest}m`
  }
  return rest === 0 ? `${hours}h` : `${hours}h ${rest}m`
}

/** API value → `<input type="datetime-local">` value (`YYYY-MM-DDTHH:mm`). */
export function toDateTimeInput(value: string | null | undefined): string {
  const match = value ? DATE_TIME_PATTERN.exec(value) : null
  return match ? `${match[1]}T${match[2]}` : ''
}

/** `<input type="datetime-local">` value → API value with seconds, or `null` when empty. */
export function fromDateTimeInput(value: string): string | null {
  const match = DATE_TIME_PATTERN.exec(value)
  return match ? `${match[1]}T${match[2]}:00` : null
}

/** Minutes since the epoch of a zone-less date-time, for comparisons only; `null` when it cannot be parsed. */
export function toEpochMinutes(value: string): number | null {
  const match = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})/.exec(value)
  if (!match) {
    return null
  }
  const [year, month, day, hour, minute] = match.slice(1).map(Number)
  return Date.UTC(year, month - 1, day, hour, minute) / 60_000
}

/** `LO381 · Warsaw (WAW) → London (LHR) · 2027-06-20 08:30`, for flight pickers. */
export function flightLabel(flight: Flight): string {
  return `${flight.flightNumber} · ${flight.origin} → ${flight.destination} · ${formatDateTime(flight.departureDateTime)}`
}
