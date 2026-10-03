import assert from 'node:assert/strict'
import test from 'node:test'
import { listPolicies } from './policyApi.js'

function mockPoliciesFetch(t, policies = []) {
  return t.mock.method(globalThis, 'fetch', async () => new Response(JSON.stringify(policies)))
}

for (const [field, value] of [
  ['name', ' Patel '],
  ['email', ' person@example.com '],
  ['policyNumber', ' POL-200 ']
]) {
  test(`listPolicies sends the ${field} filter with surrounding whitespace removed`, async (t) => {
    const policies = [{ id: 1, policyNumber: 'POL-200' }]
    const fetch = mockPoliciesFetch(t, policies)

    assert.deepEqual(await listPolicies({ [field]: value }), policies)
    const [url] = fetch.mock.calls[0].arguments
    const params = new URL(url, 'http://localhost').searchParams
    assert.deepEqual([...params], [[field, value.trim()]])
  })
}

test('listPolicies safely encodes special characters without adding query parameters', async (t) => {
  const fetch = mockPoliciesFetch(t)
  const email = 'name+tag@example.com&sort=unexpected?value=#fragment'

  await listPolicies({ email })

  const [url] = fetch.mock.calls[0].arguments
  const parsed = new URL(url, 'http://localhost')
  assert.deepEqual([...parsed.searchParams], [['email', email]])
  assert.equal(parsed.hash, '')
  assert.match(url, /%2B/)
  assert.match(url, /%26/)
})

test('listPolicies sends filters and policy-number sorting together', async (t) => {
  const fetch = mockPoliciesFetch(t)

  await listPolicies({ name: 'Patel', email: 'example.com', sort: 'policyNumber,desc' })

  const [url] = fetch.mock.calls[0].arguments
  assert.deepEqual([...new URL(url, 'http://localhost').searchParams], [
    ['name', 'Patel'],
    ['email', 'example.com'],
    ['sort', 'policyNumber,desc']
  ])
})

test('listPolicies without arguments preserves the existing request URL', async (t) => {
  const fetch = mockPoliciesFetch(t)

  assert.deepEqual(await listPolicies(), [])
  assert.deepEqual(fetch.mock.calls[0].arguments, ['/api/policies'])
})

test('listPolicies omits empty filters and unsupported fields', async (t) => {
  const fetch = mockPoliciesFetch(t)

  await listPolicies({ name: '  ', email: '', policyNumber: undefined, sort: '', search: 'ignored' })

  assert.deepEqual(fetch.mock.calls[0].arguments, ['/api/policies'])
})

test('listPolicies forwards the abort signal', async (t) => {
  const fetch = mockPoliciesFetch(t)
  const controller = new AbortController()

  await listPolicies({ policyNumber: 'POL-200' }, { signal: controller.signal })

  assert.equal(fetch.mock.calls[0].arguments[1].signal, controller.signal)
})

test('listPolicies preserves API error messages, status, and details', async (t) => {
  const details = { sort: 'Unsupported field' }
  t.mock.method(globalThis, 'fetch', async () => new Response(JSON.stringify({
    message: 'Invalid policy sort',
    details
  }), { status: 400 }))

  await assert.rejects(listPolicies({ sort: 'name,asc' }), (error) => {
    assert.equal(error.message, 'Invalid policy sort')
    assert.equal(error.status, 400)
    assert.deepEqual(error.details, details)
    return true
  })
})

test('listPolicies includes the HTTP status when an error response has no body', async (t) => {
  t.mock.method(globalThis, 'fetch', async () => new Response(null, { status: 503 }))

  await assert.rejects(listPolicies(), (error) => {
    assert.equal(error.message, 'Request failed with status 503')
    assert.equal(error.status, 503)
    assert.equal(error.details, null)
    return true
  })
})

test('listPolicies propagates network and aborted-request errors', async (t) => {
  const networkError = new TypeError('Failed to fetch')
  const abortedError = new DOMException('The request was aborted', 'AbortError')
  const fetch = t.mock.method(globalThis, 'fetch', async () => { throw networkError })

  await assert.rejects(listPolicies(), (error) => error === networkError)
  fetch.mock.mockImplementation(async () => { throw abortedError })
  await assert.rejects(listPolicies({}, { signal: new AbortController().signal }), (error) => error === abortedError)
})
