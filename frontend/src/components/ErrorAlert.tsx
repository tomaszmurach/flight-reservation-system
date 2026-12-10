import { ApiError, errorHeading, errorMessage } from '../api/client'
import { Button } from './Button'

interface ErrorAlertProps {
  error: unknown
  /** Fields shown next to their inputs; field errors for any other field are listed in the alert. */
  formFields?: readonly string[]
  /** What failed, in the user's terms, shown before the API's `detail`. */
  context?: string
  /** Shows a "Try again" button. */
  onRetry?: () => void
}

/** Shows an API error (`ProblemDetail`): status and title, the `detail` and any field errors without an input. */
export function ErrorAlert({ error, formFields = [], context, onRetry }: ErrorAlertProps) {
  if (!error) {
    return null
  }
  const apiError = error instanceof ApiError ? error : null
  const otherFieldErrors = apiError
    ? Object.entries(apiError.fieldErrors).filter(([field]) => !formFields.includes(field))
    : []
  const hasFieldErrors = apiError !== null && Object.keys(apiError.fieldErrors).length > 0

  return (
    <div
      role="alert"
      className="flex flex-wrap items-start gap-3 rounded-md border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-800"
    >
      <div className="flex-1">
        <p className="font-semibold">{errorHeading(error)}</p>
        {context && <p className="mt-0.5">{context}</p>}
        <p className="mt-0.5">
          {hasFieldErrors && otherFieldErrors.length === 0
            ? 'Please correct the highlighted fields.'
            : errorMessage(error)}
        </p>
        {otherFieldErrors.length > 0 && (
          <ul className="mt-1 list-inside list-disc">
            {otherFieldErrors.map(([field, message]) => (
              <li key={field}>
                <span className="font-mono">{field}</span>: {message}
              </li>
            ))}
          </ul>
        )}
      </div>
      {onRetry && (
        <Button variant="secondary" size="sm" onClick={onRetry}>
          Try again
        </Button>
      )}
    </div>
  )
}
