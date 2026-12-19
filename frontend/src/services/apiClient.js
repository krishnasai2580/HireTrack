const API_ROOT = '/api'

let authHandlers = {
  getToken: () => null,
  onUnauthorized: () => {},
}

const fallbackMessages = {
  400: 'Please check the information and try again.',
  401: 'Your session is invalid or has expired. Please sign in again.',
  403: 'You do not have permission to perform this action.',
  404: 'The requested information could not be found.',
  500: 'The server could not complete your request. Please try again later.',
}

export class ApiError extends Error {
  constructor(message, { status = 0, validationErrors = {} } = {}) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.validationErrors = validationErrors
  }
}

export function configureApiAuth(handlers) {
  authHandlers = { ...authHandlers, ...handlers }
}

/** Shared JSON API transport. /api stays same-origin through Vite locally and Vercel in deployment. */
export async function apiRequest(path, { method = 'GET', body, headers = {}, auth = true, responseType = 'json' } = {}) {
  const token = auth ? authHandlers.getToken() : null
  const requestHeaders = new Headers(headers)
  requestHeaders.set('Accept', responseType === 'blob' ? '*/*' : 'application/json')
  const isFormData = typeof FormData !== 'undefined' && body instanceof FormData
  if (body !== undefined && !isFormData) requestHeaders.set('Content-Type', 'application/json')
  if (token) requestHeaders.set('Authorization', `Bearer ${token}`)

  let response
  try {
    response = await fetch(`${API_ROOT}${path}`, {
      method,
      headers: requestHeaders,
      body: body === undefined ? undefined : isFormData ? body : JSON.stringify(body),
    })
  } catch {
    throw new ApiError('Could not reach HireTrack. Check that the backend is running and try again.')
  }

  if (!response.ok) {
    let payload = {}
    try {
      payload = await response.json()
    } catch {
      // Some server or proxy failures do not return a JSON body.
    }
    const status = response.status
    const message = typeof payload.message === 'string' && payload.message.trim()
      ? payload.message
      : fallbackMessages[status] || `The request failed with status ${status}.`
    const error = new ApiError(message, {
      status,
      validationErrors: payload.validationErrors && typeof payload.validationErrors === 'object'
        ? payload.validationErrors
        : {},
    })
    if (status === 401 && token) authHandlers.onUnauthorized()
    throw error
  }

  if (response.status === 204) return null
  if (responseType === 'blob') return response.blob()
  const contentType = response.headers.get('content-type') || ''
  if (!contentType.includes('application/json')) return null
  return response.json()
}
