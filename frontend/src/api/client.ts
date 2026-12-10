import type { ProblemDetail } from './types'

const API_BASE = '/api/v1'
const ERROR_TYPE_PREFIX = 'urn:pgl:error:'

interface ApiErrorInit {
  status: number
  title: string
  detail: string
  type?: string
  fieldErrors?: Record<string, string>
}

/** An error response from the API, parsed from an RFC 7807 problem document whenever one is available. */
export class ApiError extends Error {
  readonly status: number
  readonly title: string
  readonly type: string | undefined
  readonly fieldErrors: Record<string, string>

  constructor({ status, title, detail, type, fieldErrors = {} }: ApiErrorInit) {
    super(detail)
    this.name = 'ApiError'
    this.status = status
    this.title = title
    this.type = type
    this.fieldErrors = fieldErrors
  }

  get detail(): string {
    return this.message
  }

  /** Checks the stable error code, e.g. `isType('seat-already-reserved')`. */
  isType(code: string): boolean {
    return this.type === ERROR_TYPE_PREFIX + code
  }
}

const STATUS_TITLES: Record<number, string> = {
  400: 'Bad Request',
  404: 'Not Found',
  409: 'Conflict',
  500: 'Internal Server Error',
  502: 'Bad Gateway',
  503: 'Service Unavailable',
  504: 'Gateway Timeout',
}

const BACKEND_UNAVAILABLE = 'The backend is unavailable. Make sure it is running and try again.'

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

function stringOrUndefined(value: unknown): string | undefined {
  return typeof value === 'string' && value.trim() !== '' ? value : undefined
}

function toFieldErrors(value: unknown): Record<string, string> {
  if (!isRecord(value)) {
    return {}
  }
  return Object.fromEntries(
    Object.entries(value).filter((entry): entry is [string, string] => typeof entry[1] === 'string'),
  )
}

/** Turns an error response (status + parsed JSON body, or `null` for a non-JSON body) into an `ApiError`. */
export function toApiError(status: number, body: unknown): ApiError {
  const fallbackTitle = STATUS_TITLES[status] ?? 'Request Failed'
  if (isRecord(body) && (body.title !== undefined || body.detail !== undefined)) {
    const problem = body as ProblemDetail
    const title = stringOrUndefined(problem.title) ?? fallbackTitle
    return new ApiError({
      status: typeof problem.status === 'number' ? problem.status : status,
      title,
      detail: stringOrUndefined(problem.detail) ?? title,
      type: stringOrUndefined(problem.type),
      fieldErrors: toFieldErrors(problem.fieldErrors),
    })
  }
  const detail = status >= 502 && status <= 504 ? BACKEND_UNAVAILABLE : `The request failed with status ${status}.`
  return new ApiError({ status, title: fallbackTitle, detail })
}

/** Builds a query string from the non-blank parameters, e.g. `?origin=warsaw`. */
export function buildQuery(params: Record<string, string | number | null | undefined>): string {
  const query = new URLSearchParams()
  for (const [key, value] of Object.entries(params)) {
    if (value === null || value === undefined) {
      continue
    }
    const text = String(value).trim()
    if (text !== '') {
      query.set(key, text)
    }
  }
  const result = query.toString()
  return result === '' ? '' : `?${result}`
}

/** A heading for any error thrown while talking to the API, e.g. `409 Seat Already Reserved`. */
export function errorHeading(error: unknown): string {
  if (error instanceof ApiError) {
    return error.status > 0 ? `${error.status} ${error.title}` : error.title
  }
  return 'Error'
}

/** A short, user-facing message for any error thrown while talking to the API. */
export function errorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    return error.detail
  }
  return 'An unexpected error occurred.'
}

interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'DELETE'
  body?: unknown
  signal?: AbortSignal
}

async function readJson(response: Response): Promise<unknown> {
  const text = await response.text()
  if (text === '') {
    return null
  }
  try {
    return JSON.parse(text)
  } catch {
    return null
  }
}

export async function request<T>(path: string, { method = 'GET', body, signal }: RequestOptions = {}): Promise<T> {
  const headers: Record<string, string> = { Accept: 'application/json, application/problem+json' }
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json'
  }

  let response: Response
  try {
    response = await fetch(API_BASE + path, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
      signal,
    })
  } catch (error) {
    if (signal?.aborted) {
      throw error
    }
    throw new ApiError({ status: 0, title: 'Network Error', detail: BACKEND_UNAVAILABLE })
  }

  if (response.status === 204) {
    return undefined as T
  }
  const payload = await readJson(response)
  if (!response.ok) {
    throw toApiError(response.status, payload)
  }
  if (payload === null) {
    throw new ApiError({ status: response.status, title: 'Invalid Response', detail: BACKEND_UNAVAILABLE })
  }
  return payload as T
}
