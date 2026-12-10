import { describe, expect, it } from 'vitest'
import { blockedSeats, CABIN_SEAT_COUNT, isFullyBooked, splitAtAisle } from './seats'

describe('isFullyBooked', () => {
  const seats = (count: number) => Array.from({ length: count }, (_, index) => `seat-${index}`)

  it('is true only when all 120 seats are reserved', () => {
    expect(CABIN_SEAT_COUNT).toBe(120)
    expect(isFullyBooked({ reservedSeats: seats(120) })).toBe(true)
    expect(isFullyBooked({ reservedSeats: seats(119) })).toBe(false)
    expect(isFullyBooked({ reservedSeats: [] })).toBe(false)
  })
})

describe('splitAtAisle', () => {
  it('splits six columns into A-C and D-F', () => {
    expect(splitAtAisle(['A', 'B', 'C', 'D', 'E', 'F'])).toEqual([
      ['A', 'B', 'C'],
      ['D', 'E', 'F'],
    ])
  })
})

describe('blockedSeats', () => {
  it('blocks every reserved seat for a new reservation', () => {
    expect(blockedSeats(['2A', '12B'], null)).toEqual(new Set(['2A', '12B']))
  })

  it('keeps the edited reservation’s own seat selectable', () => {
    expect(blockedSeats(['2A', '12B'], '12B')).toEqual(new Set(['2A']))
  })

  it('does not modify the reserved seats', () => {
    const reserved = ['2A']

    blockedSeats(reserved, '2A')

    expect(reserved).toEqual(['2A'])
  })
})
