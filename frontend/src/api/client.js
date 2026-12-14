export const TOKEN_KEY = 'payvault_token'
export const USER_KEY = 'payvault_user'

// Empty in development (the Vite proxy handles /api).
// Set VITE_API_BASE_URL later if the API lives on another host.
const API_BASE = import.meta.env.VITE_API_BASE_URL ?? ''

export class ApiError extends Error {
  constructor(message, status) {
    super(message)
    this.name = 'ApiError'
    this.status = status
  }
}

function buildMessage(data) {
  if (data?.fieldErrors) {
    return Object.values(data.fieldErrors).join('. ')
  }
  return data?.message || 'Something went wrong. Please try again.'
}

export async function request(path, { method = 'GET', body, params } = {}) {
  const url = new URL(`${API_BASE}/api${path}`, window.location.origin)
  if (params) {
    Object.entries(params).forEach(([key, value]) => url.searchParams.set(key, value))
  }

  const headers = {}
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json'
  }
  const token = localStorage.getItem(TOKEN_KEY)
  if (token) {
    headers.Authorization = `Bearer ${token}`
  }

  let response
  try {
    response = await fetch(url, {
      method,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
    })
  } catch {
    throw new ApiError('Cannot reach the server. Is the backend running?', 0)
  }

  const data = await response.json().catch(() => null)

  if (!response.ok) {
    // An expired or invalid token on a protected call: tell the app to log out
    if (response.status === 401 && !path.startsWith('/auth/')) {
      window.dispatchEvent(new Event('auth:logout'))
    }
    throw new ApiError(buildMessage(data), response.status)
  }
  return data
}