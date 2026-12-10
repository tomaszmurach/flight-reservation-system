import { useCallback, useEffect, useState } from 'react'

export type Loader<T> = (signal: AbortSignal) => Promise<T>

interface LoadResult<T> {
  loader: Loader<T>
  token: number
  data?: T
  error?: unknown
}

export interface ApiData<T> {
  /** The latest successful result; kept while a newer request is in flight. */
  data: T | undefined
  /** The error of the current request, if it failed. */
  error: unknown
  loading: boolean
  reload: () => void
}

/**
 * Runs `loader` whenever it changes (wrap it in `useCallback`) or `reload()` is called. Pass `null` to load
 * nothing. Requests that are superseded or unmounted are aborted, so a slow response never overwrites a newer one.
 */
export function useApiData<T>(loader: Loader<T> | null): ApiData<T> {
  const [token, setToken] = useState(0)
  const [result, setResult] = useState<LoadResult<T> | null>(null)

  useEffect(() => {
    if (loader === null) {
      return
    }
    const controller = new AbortController()
    loader(controller.signal).then(
      (data) => {
        if (!controller.signal.aborted) {
          setResult({ loader, token, data })
        }
      },
      (error: unknown) => {
        if (!controller.signal.aborted) {
          // Keep the last good data only if it came from the same loader (e.g. a failed reload of the same list),
          // never data that belongs to another loader (e.g. the seat map of a previously selected flight).
          setResult((previous) => ({
            loader,
            token,
            data: previous?.loader === loader ? previous.data : undefined,
            error,
          }))
        }
      },
    )
    return () => controller.abort()
  }, [loader, token])

  const reload = useCallback(() => setToken((value) => value + 1), [])
  if (loader === null) {
    return { data: undefined, error: undefined, loading: false, reload }
  }
  const current = result !== null && result.loader === loader && result.token === token

  return {
    data: result?.data,
    error: current ? result.error : undefined,
    loading: !current,
    reload,
  }
}
