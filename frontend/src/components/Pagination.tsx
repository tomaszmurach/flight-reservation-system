import { PAGE_SIZES, type Page, type PageSize } from '../utils/pagination'
import { Button } from './Button'
import { inputClass } from './styles'

interface PaginationProps {
  page: Page<unknown>
  pageSize: PageSize
  onPageChange: (page: number) => void
  onPageSizeChange: (pageSize: PageSize) => void
}

/** Navigation bar under a table: range shown, previous / next and rows per page. */
export function Pagination({ page, pageSize, onPageChange, onPageSizeChange }: PaginationProps) {
  return (
    <nav
      aria-label="Pagination"
      className="flex flex-wrap items-center justify-between gap-3 border-t border-slate-200 px-4 py-3 text-sm text-slate-600"
    >
      <p>
        Showing <span className="font-semibold text-slate-900">{page.from}</span>–
        <span className="font-semibold text-slate-900">{page.to}</span> of{' '}
        <span className="font-semibold text-slate-900">{page.total}</span>
      </p>
      <div className="flex flex-wrap items-center gap-3">
        <label className="flex items-center gap-2 whitespace-nowrap">
          Rows per page
          <select
            className={`${inputClass(false)} w-20 py-1`}
            value={pageSize}
            onChange={(event) => onPageSizeChange(Number(event.target.value) as PageSize)}
          >
            {PAGE_SIZES.map((size) => (
              <option key={size} value={size}>
                {size}
              </option>
            ))}
          </select>
        </label>
        <div className="flex items-center gap-2">
          <Button
            variant="secondary"
            size="sm"
            disabled={page.page <= 1}
            onClick={() => onPageChange(page.page - 1)}
          >
            Previous
          </Button>
          <span aria-live="polite">
            Page {page.page} of {page.pageCount}
          </span>
          <Button
            variant="secondary"
            size="sm"
            disabled={page.page >= page.pageCount}
            onClick={() => onPageChange(page.page + 1)}
          >
            Next
          </Button>
        </div>
      </div>
    </nav>
  )
}
