import { describe, expect, it } from 'vitest'
import { formatDateTime, formatDuration, fromDateTimeInput, toDateTimeInput, toEpochMinutes } from './format'

describe('date-time formatting', () => {
  it('formats API values without converting the time zone', () => {
    expect(formatDateTime('2027-06-20T08:30:00')).toBe('2027-06-20 08:30')
    expect(formatDateTime(null)).toBe('—')
  })

  it('converts between API values and datetime-local input values', () => {
    expect(toDateTimeInput('2027-06-20T08:30:00')).toBe('2027-06-20T08:30')
    expect(toDateTimeInput(null)).toBe('')
    expect(fromDateTimeInput('2027-06-20T08:30')).toBe('2027-06-20T08:30:00')
    expect(fromDateTimeInput('')).toBeNull()
  })

  it('compares date-times across a daylight saving change by wall-clock minutes', () => {
    const before = toEpochMinutes('2027-03-28T01:30')
    const after = toEpochMinutes('2027-03-28T03:30')

    expect(before).not.toBeNull()
    expect(after! - before!).toBe(120)
    expect(toEpochMinutes('not a date')).toBeNull()
  })
})

describe('formatDuration', () => {
  it.each([
    [45, '45m'],
    [60, '1h'],
    [165, '2h 45m'],
    [1440, '24h'],
  ])('formats %i minutes as %s', (minutes, expected) => {
    expect(formatDuration(minutes)).toBe(expected)
  })
})
