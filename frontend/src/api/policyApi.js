const BASE_URL = '/api/policies'

async function parseResponse(response) {
  const text = await response.text()
  const data = text ? JSON.parse(text) : null

  if (!response.ok) {
    const message = data && data.message ? data.message : `Request failed with status ${response.status}`
    const details = data && data.details ? data.details : null
    const error = new Error(message)
    error.status = response.status
    error.details = details
    throw error
  }

  return data
}

export async function listPolicies(filters = {}, { signal } = {}) {
  const params = new URLSearchParams()
  for (const field of ['name', 'email', 'policyNumber', 'sort']) {
    const value = filters[field]
    if (typeof value === 'string' && value.trim()) {
      params.set(field, value.trim())
    }
  }

  const query = params.toString()
  const url = query ? `${BASE_URL}?${query}` : BASE_URL
  const response = signal ? await fetch(url, { signal }) : await fetch(url)
  return parseResponse(response)
}

export async function createPolicy(payload) {
  const response = await fetch(BASE_URL, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload)
  })
  return parseResponse(response)
}

export async function previewPolicyImport(file, { signal } = {}) {
  const formData = new FormData()
  formData.append('file', file)

  const response = await fetch(`${BASE_URL}/import/preview`, {
    method: 'POST',
    body: formData,
    signal
  })
  return parseResponse(response)
}

export async function commitPolicyImport(importId) {
  const response = await fetch(`${BASE_URL}/import/commit`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ importId })
  })
  return parseResponse(response)
}

export async function updatePolicy(id, payload) {
  const response = await fetch(`${BASE_URL}/${id}`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload)
  })
  return parseResponse(response)
}

export async function deletePolicy(id) {
  const response = await fetch(`${BASE_URL}/${id}`, { method: 'DELETE' })
  if (!response.ok) {
    await parseResponse(response)
  }
}
