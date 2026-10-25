import { csrfRequest, parseResponse } from './http.js'

export async function currentUser({ signal } = {}) {
  return parseResponse(await fetch('/api/auth/me', { signal }), { notifyUnauthorized: false })
}

export function login(username, password) {
  return csrfRequest('/api/auth/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({ username, password }).toString()
  }, { notifyUnauthorized: false })
}

export function register(username, password) {
  return csrfRequest('/api/auth/register', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username, password })
  }, { notifyUnauthorized: false })
}

export function logout() {
  return csrfRequest('/api/auth/logout', { method: 'POST' })
}
