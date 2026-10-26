import { csrfRequest, parseResponse } from './http.js'

const BASE_URL = '/api/policies'

export async function listPolicies(filters = {}, { signal } = {}) {
  return fetchPolicyList(BASE_URL, filters, signal)
}

export async function listDeletedPolicies(filters = {}, { signal } = {}) {
  return fetchPolicyList(`${BASE_URL}/deleted`, filters, signal)
}

async function fetchPolicyList(baseUrl, filters, signal) {
  const params = new URLSearchParams()
  for (const field of ['name', 'email', 'policyNumber', 'sort']) {
    const value = filters[field]
    if (typeof value === 'string' && value.trim()) {
      params.set(field, value.trim())
    }
  }

  const query = params.toString()
  const url = query ? `${baseUrl}?${query}` : baseUrl
  const response = signal ? await fetch(url, { signal }) : await fetch(url)
  return parseResponse(response)
}

export async function createPolicy(payload) {
  return csrfRequest(BASE_URL, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload)
  })
}

export async function previewPolicyImport(file, { signal } = {}) {
  const formData = new FormData()
  formData.append('file', file)

  return csrfRequest(`${BASE_URL}/import/preview`, {
    method: 'POST',
    body: formData,
    signal
  })
}

export async function commitPolicyImport(importId) {
  return csrfRequest(`${BASE_URL}/import/commit`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ importId })
  })
}

export async function updatePolicy(id, payload) {
  return csrfRequest(`${BASE_URL}/${id}`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload)
  })
}

export async function deletePolicy(id) {
  return csrfRequest(`${BASE_URL}/${id}`, { method: 'DELETE' })
}

export async function restorePolicy(id) {
  return csrfRequest(`${BASE_URL}/${id}/restore`, { method: 'PUT' })
}
