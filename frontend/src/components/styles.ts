export function inputClass(invalid: boolean): string {
  const base =
    'block w-full rounded-md border bg-white px-3 py-2 text-sm text-slate-900 shadow-sm placeholder:text-slate-400 ' +
    'focus:outline-none focus:ring-2 disabled:cursor-not-allowed disabled:bg-slate-100'
  return invalid
    ? `${base} border-red-400 focus:border-red-500 focus:ring-red-200`
    : `${base} border-slate-300 focus:border-indigo-500 focus:ring-indigo-200`
}

/** Id of the element holding a form field's error message, for `aria-describedby`. */
export function fieldErrorId(fieldId: string): string {
  return `${fieldId}-error`
}

export const tableHeadClass = 'px-4 py-3 text-left text-xs font-semibold uppercase tracking-wide text-slate-500'
export const tableCellClass = 'px-4 py-3 align-top text-sm text-slate-700'
