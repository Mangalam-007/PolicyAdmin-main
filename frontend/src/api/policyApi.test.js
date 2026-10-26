import assert from 'node:assert/strict'
import test from 'node:test'
import { listPolicies, listDeletedPolicies, restorePolicy, previewPolicyImport, commitPolicyImport } from './policyApi.js'

function mockPoliciesFetch(t, policies = []) {
  return t.mock.method(globalThis, 'fetch', async (url) => new Response(JSON.stringify(
    url === '/api/auth/csrf' ? { headerName: 'X-CSRF-TOKEN', token: 'test-token' } : policies
  )))
}

test('deleted list forwards search, sorting, and cancellation to its separate endpoint', async (t) => {
  const policies = [{ id: 7, active: false }]
  const fetch = mockPoliciesFetch(t, policies)
  const controller = new AbortController()
  assert.deepEqual(await listDeletedPolicies({ name: ' Jane ', sort: 'policyNumber,asc' },
    { signal: controller.signal }), policies)
  const [url, options] = fetch.mock.calls[0].arguments
  const parsed = new URL(url, 'http://localhost')
  assert.equal(parsed.pathname, '/api/policies/deleted')
  assert.deepEqual([...parsed.searchParams], [['name', 'Jane'], ['sort', 'policyNumber,asc']])
  assert.equal(options.signal, controller.signal)
})

test('restore sends a CSRF-protected PUT without a policy body', async (t) => {
  const policy = { id: 7, active: true }
  const fetch = mockPoliciesFetch(t, policy)
  assert.deepEqual(await restorePolicy(7), policy)
  const [url, options] = fetch.mock.calls[1].arguments
  assert.equal(url, '/api/policies/7/restore')
  assert.equal(options.method, 'PUT')
  assert.equal(options.headers['X-CSRF-TOKEN'], 'test-token')
  assert.equal(options.body, undefined)
})

test('restore preserves backend conflict messages for display', async (t) => {
  t.mock.method(globalThis, 'fetch', async (url) => new Response(JSON.stringify(
    url === '/api/auth/csrf' ? { headerName: 'X-CSRF-TOKEN', token: 'token' }
      : { message: 'Another request is modifying this data. Retry the request.' }
  ), { status: url === '/api/auth/csrf' ? 200 : 409 }))
  await assert.rejects(restorePolicy(7), (error) => error.status === 409
    && error.message.includes('Another request'))
})

test('previewPolicyImport uploads the file under the backend multipart field name', async (t) => {
  const preview = { importId: 'preview-id', canImport: true, rows: [] }
  const fetch = mockPoliciesFetch(t, preview)
  const file = new File(['policyNumber,customerName\nPOL-1,Jane'], 'policies.csv', { type: 'text/csv' })
  const controller = new AbortController()

  assert.deepEqual(await previewPolicyImport(file, { signal: controller.signal }), preview)

  const [url, options] = fetch.mock.calls[1].arguments
  assert.equal(url, '/api/policies/import/preview')
  assert.equal(options.method, 'POST')
  assert.ok(options.body instanceof FormData)
  assert.deepEqual([...options.body.keys()], ['file'])
  assert.equal(options.body.get('file').name, 'policies.csv')
  assert.equal(await options.body.get('file').text(), await file.text())
  assert.equal(options.signal, controller.signal)
  // The browser supplies Content-Type, including the multipart boundary.
  assert.equal(options.headers['Content-Type'], undefined)
  assert.equal(options.headers['X-CSRF-TOKEN'], 'test-token')
})

test('commitPolicyImport sends only the saved import ID as JSON', async (t) => {
  const result = { importId: 'preview-id', status: 'COMMITTED', imported: 2, failed: 0 }
  const fetch = mockPoliciesFetch(t, result)

  assert.deepEqual(await commitPolicyImport('preview-id'), result)

  const [url, options] = fetch.mock.calls[1].arguments
  assert.equal(url, '/api/policies/import/commit')
  assert.equal(options.method, 'POST')
  assert.equal(options.headers['Content-Type'], 'application/json')
  assert.equal(options.headers['X-CSRF-TOKEN'], 'test-token')
  assert.deepEqual(JSON.parse(options.body), { importId: 'preview-id' })
})

test('previewPolicyImport returns invalid row feedback without treating it as an HTTP error', async (t) => {
  const preview = {
    importId: 'preview-id', canImport: false,
    rows: [{ rowNumber: 2, errors: [{ field: 'email', message: 'Invalid email' }] }]
  }
  mockPoliciesFetch(t, preview)

  assert.deepEqual(await previewPolicyImport(new File(['bad'], 'policies.csv')), preview)
})

test('import functions preserve backend errors for display in the UI', async (t) => {
  t.mock.method(globalThis, 'fetch', async () => new Response(JSON.stringify({
    message: 'Import preview has expired', details: ['Preview the file again']
  }), { status: 409 }))

  for (const call of [
    () => previewPolicyImport(new File(['csv'], 'policies.csv')),
    () => commitPolicyImport('preview-id')
  ]) {
    await assert.rejects(call, (error) => {
      assert.equal(error.status, 409)
      assert.equal(error.message, 'Import preview has expired')
      assert.deepEqual(error.details, ['Preview the file again'])
      return true
    })
  }
})

test('previewPolicyImport propagates cancellation without replacing the error', async (t) => {
  const aborted = new DOMException('Aborted', 'AbortError')
  t.mock.method(globalThis, 'fetch', async () => { throw aborted })

  await assert.rejects(previewPolicyImport(new File(['csv'], 'policies.csv')), (error) => error === aborted)
})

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
