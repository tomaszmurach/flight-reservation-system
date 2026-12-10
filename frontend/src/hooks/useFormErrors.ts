import { useCallback, useState } from 'react'
import { ApiError } from '../api/client'

/**
 * Holds the submit error and the per-field errors of a form. Field errors come either from client-side
 * validation or from the API's `fieldErrors`; editing a field clears its error.
 */
export function useFormErrors<Field extends string>() {
  const [fieldErrors, setFieldErrors] = useState<Partial<Record<Field, string>>>({})
  const [submitError, setSubmitError] = useState<unknown>(null)

  const clearField = useCallback((field: Field) => {
    setFieldErrors((current) => {
      if (current[field] === undefined) {
        return current
      }
      const next = { ...current }
      delete next[field]
      return next
    })
  }, [])

  const reset = useCallback(() => {
    setFieldErrors({})
    setSubmitError(null)
  }, [])

  const fail = useCallback((error: unknown) => {
    setSubmitError(error)
    setFieldErrors(error instanceof ApiError ? (error.fieldErrors as Partial<Record<Field, string>>) : {})
  }, [])

  return { fieldErrors, setFieldErrors, submitError, clearField, reset, fail }
}
