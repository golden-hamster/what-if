import { getAccessToken } from '../auth/authStorage'

export interface ApiResponse<T> {
  code: number
  message: string
  data: T
}

export class ApiError extends Error {
  readonly status: number
  readonly body: unknown

  constructor(message: string, status: number, body: unknown) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.body = body
  }
}

export const API_BASE_URL = import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080'

type RequestOptions = Omit<RequestInit, 'body'> & {
  auth?: boolean
  body?: unknown
}

export async function request<T>(
  path: string,
  { auth = true, body, headers, ...init }: RequestOptions = {},
): Promise<ApiResponse<T>> {
  const requestHeaders = new Headers(headers)
  const token = auth ? getAccessToken() : null

  if (body !== undefined && !requestHeaders.has('Content-Type')) {
    requestHeaders.set('Content-Type', 'application/json')
  }

  if (token !== null) {
    requestHeaders.set('Authorization', `Bearer ${token}`)
  }

  const response = await fetch(`${API_BASE_URL}${path}`, {
    ...init,
    headers: requestHeaders,
    body: body === undefined ? undefined : JSON.stringify(body),
  })

  const responseBody = await parseResponseBody(response)

  if (!response.ok) {
    throw new ApiError(getErrorMessage(response, responseBody), response.status, responseBody)
  }

  return responseBody as ApiResponse<T>
}

async function parseResponseBody(response: Response): Promise<unknown> {
  const contentType = response.headers.get('content-type')
  const text = await response.text()

  if (text.length === 0) {
    return null
  }

  if (contentType?.includes('application/json')) {
    return JSON.parse(text)
  }

  return text
}

function getErrorMessage(response: Response, responseBody: unknown): string {
  if (isApiErrorBody(responseBody)) {
    return responseBody.message
  }

  if (typeof responseBody === 'string' && responseBody.length > 0) {
    return responseBody
  }

  return response.statusText || '요청을 처리하지 못했습니다.'
}

function isApiErrorBody(value: unknown): value is ApiResponse<null> {
  return (
    typeof value === 'object' &&
    value !== null &&
    'message' in value &&
    typeof value.message === 'string'
  )
}
