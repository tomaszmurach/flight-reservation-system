export const PAGE_SIZES = [15, 30, 50] as const

export type PageSize = (typeof PAGE_SIZES)[number]

export interface Page<T> {
  items: T[]
  /** The page actually shown (1-based), clamped to the available pages. */
  page: number
  pageCount: number
  /** 1-based position of the first and last item shown; both 0 when there are no items. */
  from: number
  to: number
  total: number
}

/** Number of pages; an empty list still has one (empty) page. */
export function pageCount(total: number, pageSize: number): number {
  return Math.max(1, Math.ceil(total / pageSize))
}

/** Keeps a page number within `1..pageCount`, e.g. after the last item of the last page was removed. */
export function clampPage(page: number, total: number, pageSize: number): number {
  return Math.min(Math.max(1, Math.floor(page)), pageCount(total, pageSize))
}

/** Cuts one page out of `items`; the requested page is clamped first. */
export function paginate<T>(items: readonly T[], page: number, pageSize: number): Page<T> {
  const total = items.length
  const current = clampPage(page, total, pageSize)
  const start = (current - 1) * pageSize
  const pageItems = items.slice(start, start + pageSize)
  return {
    items: pageItems,
    page: current,
    pageCount: pageCount(total, pageSize),
    from: pageItems.length === 0 ? 0 : start + 1,
    to: start + pageItems.length,
    total,
  }
}

/** The page holding the first item that matches, or `null` when none does. */
export function pageOf<T>(items: readonly T[], pageSize: number, matches: (item: T) => boolean): number | null {
  const index = items.findIndex(matches)
  return index === -1 ? null : Math.floor(index / pageSize) + 1
}
