import test from 'node:test'
import assert from 'node:assert/strict'
import { currentUser, login, register, logout } from './authApi.js'
import { createPolicy, updatePolicy, deletePolicy } from './policyApi.js'

function fakeServer(t, reply) {
  let tokens = 0
  return t.mock.method(globalThis, 'fetch', async (url, options) => {
    if (url === '/api/auth/csrf') {
      tokens += 1
      return Response.json({ headerName: 'X-CSRF-TOKEN', token: `token-${tokens}` })
    }
    return reply(url, options)
  })
}

test('login obtains CSRF and encodes credentials as form fields', async (t) => {
  const user = { username: 'test-user', authorities: ['ROLE_VIEWER'] }
  const fetch = fakeServer(t, () => Response.json(user))
  assert.deepEqual(await login('test-user', 'a+&= password'), user)
  const [url, options] = fetch.mock.calls[1].arguments
  assert.equal(url, '/api/auth/login')
  assert.equal(options.method, 'POST')
  assert.equal(options.headers['X-CSRF-TOKEN'], 'token-1')
  assert.equal(options.headers['Content-Type'], 'application/x-www-form-urlencoded')
  assert.deepEqual(Object.fromEntries(new URLSearchParams(options.body)), {
    username: 'test-user', password: 'a+&= password'
  })
})

test('registration sends only username and password, never a client-selected role', async (t) => {
  const fetch = fakeServer(t, () => Response.json({ username: 'test-user', role: 'VIEWER' }, { status: 201 }))
  await register('test-user', 'generated-for-test')
  const [url, options] = fetch.mock.calls[1].arguments
  assert.equal(url, '/api/auth/register')
  assert.deepEqual(JSON.parse(options.body), { username: 'test-user', password: 'generated-for-test' })
  assert.equal(options.headers['X-CSRF-TOKEN'], 'token-1')
})

test('logout gets a fresh token after login and accepts a 204 response', async (t) => {
  const fetch = fakeServer(t, (url) => url.endsWith('/logout')
    ? new Response(null, { status: 204 }) : Response.json({ username: 'user' }))
  await login('user', 'test-input')
  assert.equal(await logout(), null)
  const [url, options] = fetch.mock.calls[3].arguments
  assert.equal(url, '/api/auth/logout')
  assert.equal(options.headers['X-CSRF-TOKEN'], 'token-2')
  assert.equal(options.body, undefined)
})

test('policy create update and delete each include a fresh CSRF header', async (t) => {
  const fetch = fakeServer(t, () => Response.json({ id: 1 }))
  await createPolicy({ policyNumber: 'TEST' })
  await updatePolicy(1, { policyNumber: 'UPDATED' })
  await deletePolicy(1)
  const writes = fetch.mock.calls.filter((call) => call.arguments[0] !== '/api/auth/csrf')
  assert.deepEqual(writes.map((call) => call.arguments[1].method), ['POST', 'PUT', 'DELETE'])
  assert.deepEqual(writes.map((call) => call.arguments[1].headers['X-CSRF-TOKEN']), ['token-1', 'token-2', 'token-3'])
})

test('session probe forwards cancellation and preserves anonymous 401', async (t) => {
  const fetch = t.mock.method(globalThis, 'fetch', async () => Response.json({ message: 'Sign in is required' }, { status: 401 }))
  const controller = new AbortController()
  await assert.rejects(currentUser({ signal: controller.signal }), (error) => error.status === 401)
  assert.equal(fetch.mock.calls[0].arguments[1].signal, controller.signal)
})

test('a failed CSRF request prevents the write from being sent', async (t) => {
  const fetch = t.mock.method(globalThis, 'fetch', async () => new Response(null, { status: 503 }))
  await assert.rejects(register('user', 'test-input'), (error) => error.status === 503)
  assert.equal(fetch.mock.calls.length, 1)
})

test('failed login is displayed without a session-expired event; protected 401 clears the session', async (t) => {
  const events = new EventTarget()
  const original = Object.getOwnPropertyDescriptor(globalThis, 'window')
  Object.defineProperty(globalThis, 'window', { configurable: true, value: events })
  t.after(() => {
    if (original) Object.defineProperty(globalThis, 'window', original)
    else delete globalThis.window
  })
  let expired = 0
  events.addEventListener('session-expired', () => { expired += 1 })
  fakeServer(t, () => Response.json({ message: 'Unauthorized' }, { status: 401 }))
  await assert.rejects(login('user', 'wrong'), (error) => error.status === 401)
  assert.equal(expired, 0)
  await assert.rejects(createPolicy({}), (error) => error.status === 401)
  assert.equal(expired, 1)
})
