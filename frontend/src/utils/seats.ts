/** Every flight has the same cabin: rows 1–20 with seats A–F. */
export const CABIN_SEAT_COUNT = 120

/** Whether every seat of the flight is reserved. */
export function isFullyBooked(flight: { reservedSeats: readonly string[] }): boolean {
  return flight.reservedSeats.length >= CABIN_SEAT_COUNT
}

/** Splits the cabin columns into the two blocks on either side of the aisle, e.g. `A B C | D E F`. */
export function splitAtAisle(columns: string[]): [string[], string[]] {
  const middle = Math.ceil(columns.length / 2)
  return [columns.slice(0, middle), columns.slice(middle)]
}

/**
 * Seats that cannot be chosen in the reservation form. When editing a reservation on its own flight, the
 * reservation's current seat is reported as reserved by the API but must stay selectable.
 */
export function blockedSeats(reservedSeats: string[], ownSeat: string | null): Set<string> {
  const blocked = new Set(reservedSeats)
  if (ownSeat !== null) {
    blocked.delete(ownSeat)
  }
  return blocked
}
