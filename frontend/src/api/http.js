// The browser owns the HttpOnly session cookie. No credentials are persisted here.
export async function parseResponse(response, { notifyUnauthorized = true } = {}) {
  const text = await response.text()
  let data = null
  try { data = text ? JSON.parse(text) : null } catch { /* A proxy can return non-JSON errors. */ }
  if (!response.ok) {
    if (response.status === 401 && notifyUnauthorized && typeof window !== 'undefined') {
      window.dispatchEvent(new Event('session-expired'))
    }
    const error = new Error(data?.message || `Request failed with status ${response.status}`)
    error.status = response.status
    error.details = data?.details ?? null
    throw error
  }
  return data
}

export async function csrfRequest(url, options = {}, responseOptions) {
  // Fetch each time: login/logout rotate the CSRF token, and other tabs may change sessions.
  const csrfResponse = await fetch('/api/auth/csrf', { signal: options.signal })
  const csrf = await parseResponse(csrfResponse, responseOptions)
  const response = await fetch(url, {
    ...options,
    headers: { ...options.headers, [csrf.headerName]: csrf.token }
  })
  return parseResponse(response, responseOptions)
}
