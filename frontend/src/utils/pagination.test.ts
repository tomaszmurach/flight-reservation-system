import { describe, expect, it } from 'vitest'
import { clampPage, pageCount, pageOf, paginate } from './pagination'

const items = Array.from({ length: 125 }, (_, index) => ({ id: index + 1 }))

describe('paginate', () => {
  it('cuts the first page', () => {
    const page = paginate(items, 1, 15)

    expect(page.items.map((item) => item.id)).toEqual(Array.from({ length: 15 }, (_, index) => index + 1))
    expect(page).toMatchObject({ page: 1, pageCount: 9, from: 1, to: 15, total: 125 })
  })

  it('cuts a partial last page', () => {
    const page = paginate(items, 9, 15)

    expect(page.items.map((item) => item.id)).toEqual([121, 122, 123, 124, 125])
    expect(page).toMatchObject({ page: 9, from: 121, to: 125 })
  })

  it('shows the last page when the requested page no longer exists', () => {
    // The only item of page 3 was cancelled: 30 items remain on two pages.
    const page = paginate(items.slice(0, 30), 3, 15)

    expect(page.page).toBe(2)
    expect(page.items[0].id).toBe(16)
  })

  it('handles an empty list', () => {
    expect(paginate([], 4, 15)).toEqual({ items: [], page: 1, pageCount: 1, from: 0, to: 0, total: 0 })
  })
})

describe('clampPage', () => {
  it.each([
    [0, 1],
    [-3, 1],
    [5, 5],
    [10, 9],
  ])('clamps page %i to %i for 125 items of 15', (requested, expected) => {
    expect(clampPage(requested, 125, 15)).toBe(expected)
  })

  it('moves back a page after the last item of the last page is removed', () => {
    expect(clampPage(3, 30, 15)).toBe(2)
  })
})

describe('pageCount', () => {
  it('rounds up and never returns zero', () => {
    expect(pageCount(125, 50)).toBe(3)
    expect(pageCount(30, 15)).toBe(2)
    expect(pageCount(0, 15)).toBe(1)
  })
})

describe('pageOf', () => {
  it('finds the page of a newly created item', () => {
    expect(pageOf(items, 15, (item) => item.id === 1)).toBe(1)
    expect(pageOf(items, 15, (item) => item.id === 16)).toBe(2)
    expect(pageOf(items, 30, (item) => item.id === 125)).toBe(5)
  })

  it('returns null when the item is not in the list', () => {
    expect(pageOf(items, 15, (item) => item.id === 999)).toBeNull()
  })
})
