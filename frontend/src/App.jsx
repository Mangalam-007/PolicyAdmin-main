import { useCallback, useEffect, useRef, useState } from 'react'
import PolicyList from './components/PolicyList.jsx'
import PolicyDetail from './components/PolicyDetail.jsx'
import PolicyImport from './components/PolicyImport.jsx'
import AuthForm from './components/AuthForm.jsx'
import { currentUser, logout } from './api/authApi.js'
import { listPolicies, listDeletedPolicies, restorePolicy, createPolicy, updatePolicy, deletePolicy } from './api/policyApi.js'

export default function App() {
  const [user, setUser] = useState(null)
  const [checking, setChecking] = useState(true)
  const [authError, setAuthError] = useState(null)
  const [notice, setNotice] = useState(null)
  const [attempt, setAttempt] = useState(0)
  const [loggingOut, setLoggingOut] = useState(false)

  useEffect(() => {
    const controller = new AbortController()
    setChecking(true)
    setAuthError(null)
    currentUser({ signal: controller.signal })
      .then((account) => { if (!controller.signal.aborted) setUser(account) })
      .catch((error) => {
        if (controller.signal.aborted) return
        if (error.status === 401) setUser(null)
        else setAuthError(error.message)
      })
      .finally(() => { if (!controller.signal.aborted) setChecking(false) })
    return () => controller.abort()
  }, [attempt])

  useEffect(() => {
    function expired() {
      setUser(null)
      setNotice('Your session ended. Please sign in again.')
    }
    window.addEventListener('session-expired', expired)
    return () => window.removeEventListener('session-expired', expired)
  }, [])

  async function signOut() {
    if (loggingOut) return
    setLoggingOut(true)
    setAuthError(null)
    try {
      await logout()
      setUser(null)
      setNotice('You have signed out.')
    } catch (error) {
      if (error.status === 401) setUser(null)
      else setAuthError(`Unable to sign out. ${error.message}`)
    } finally {
      setLoggingOut(false)
    }
  }

  if (checking) return <main className="auth-page"><p role="status">Checking your session…</p></main>
  if (!user && authError) return (
    <main className="auth-page"><section className="auth-card">
      <h1>Unable to connect</h1><p role="alert">{authError}</p>
      <button className="btn" onClick={() => setAttempt((value) => value + 1)}>Retry connection</button>
    </section></main>
  )
  if (!user) return <AuthForm notice={notice} onAuthenticated={(account) => {
    setNotice(null)
    setAuthError(null)
    setUser(account)
  }} />

  return <PolicyWorkspace key={user.username} user={user} onLogout={signOut}
    loggingOut={loggingOut} authError={authError} />
}

function PolicyWorkspace({ user, onLogout, loggingOut, authError }) {
  const canEdit = user.authorities?.includes('ROLE_ADMIN') ?? false
  const [deletedView, setDeletedView] = useState(false)
  const [mutating, setMutating] = useState(false)
  const [message, setMessage] = useState(null)
  const [policies, setPolicies] = useState([])
  const [selection, setSelection] = useState({ id: null, mode: 'empty' })
  const [listQuery, setListQuery] = useState({})
  const queryRef = useRef(listQuery)
  const requestRef = useRef(null)
  const [loading, setLoading] = useState(true)
  const [loadError, setLoadError] = useState(null)

  const refresh = useCallback(async ({ selectFirst = true, keepId = null } = {}) => {
    requestRef.current?.abort()
    const request = new AbortController()
    requestRef.current = request
    setLoading(true)
    setLoadError(null)
    try {
      const load = deletedView ? listDeletedPolicies : listPolicies
      const data = await load(queryRef.current, { signal: request.signal })
      if (request.signal.aborted) return
      // Keep unchanged records stable so sorting does not reset unsaved detail edits.
      setPolicies((current) => {
        const existingById = new Map(current.map((policy) => [policy.id, policy]))
        return data.map((policy) => {
          const existing = existingById.get(policy.id)
          return existing && Object.keys(policy).every((field) => policy[field] === existing[field])
            ? existing
            : policy
        })
      })
      setSelection((current) => {
        if (current.mode === 'new' && keepId == null) return current
        const wantedId = keepId ?? current.id
        if (data.some((policy) => policy.id === wantedId)) {
          return { id: wantedId, mode: 'edit' }
        }
        return selectFirst && data.length > 0
          ? { id: data[0].id, mode: 'edit' }
          : { id: null, mode: 'empty' }
      })
    } catch (err) {
      if (request.signal.aborted) return
      setPolicies([])
      setSelection((current) => current.mode === 'new' ? current : { id: null, mode: 'empty' })
      setLoadError(err.message)
    } finally {
      if (!request.signal.aborted) setLoading(false)
    }
  }, [deletedView])

  useEffect(() => {
    queryRef.current = listQuery
    refresh()
    return () => requestRef.current?.abort()
  }, [listQuery, refresh])

  function handleSearch(field, value) {
    const term = value.trim()
    setListQuery((current) => ({
      ...(current.sort ? { sort: current.sort } : {}),
      ...(term ? { [field]: term } : {})
    }))
  }

  function handleSort() {
    setListQuery((current) => ({
      ...current,
      sort: current.sort === 'policyNumber,asc' ? 'policyNumber,desc' : 'policyNumber,asc'
    }))
  }

  function handleSelect(policy) {
    setSelection({ id: policy.id, mode: 'edit' })
  }

  function handleAddNew() {
    setSelection({ id: null, mode: 'new' })
  }

  function handleCancel() {
    if (policies.length > 0) {
      setSelection({ id: policies[0].id, mode: 'edit' })
    } else {
      setSelection({ id: null, mode: 'empty' })
    }
  }

  async function handleCreate(form) {
    setMutating(true)
    try {
      const created = await createPolicy(form)
      setSelection({ id: created.id, mode: 'edit' })
      await refresh({ keepId: created.id })
    } finally { setMutating(false) }
  }

  async function handleUpdate(id, form) {
    setMutating(true)
    try {
      await updatePolicy(id, form)
      await refresh({ keepId: id })
    } finally { setMutating(false) }
  }

  async function handleDelete(id) {
    setMutating(true)
    try {
      await deletePolicy(id)
      setMessage('Policy deleted. You can recover it from Deleted policies.')
      await refresh({ selectFirst: true })
    } finally { setMutating(false) }
  }

  async function handleRestore(id) {
    setMutating(true)
    try {
      await restorePolicy(id)
      setMessage('Policy restored. It is available under Active policies.')
      await refresh({ selectFirst: true })
    } finally { setMutating(false) }
  }

  function changeView(deleted) {
    if (deleted === deletedView || mutating) return
    requestRef.current?.abort()
    setPolicies([])
    setSelection({ id: null, mode: 'empty' })
    setLoading(true)
    setLoadError(null)
    setMessage(null)
    setDeletedView(deleted)
  }

  const { id: selectedId, mode } = selection
  const selectedPolicy = policies.find((policy) => policy.id === selectedId) ?? null
  const isFiltered = Boolean(listQuery.name || listQuery.email || listQuery.policyNumber)
  const sortDirection = listQuery.sort?.split(',')[1] ?? null

  return (
    <div className="app-shell">
      <div className="topbar">
        <div className="wordmark">
          <div className="mark">PN</div>
          <span>PolicyFlow</span>
        </div>
        <div className="count">
          {loading ? 'Loading…' : loadError ? 'Policies unavailable' : `${policies.length} ${policies.length === 1 ? 'policy' : 'policies'}${isFiltered ? ' found' : ''}`}
        </div>
      </div>

      <div className="topbar session-actions">
        <span>Signed in as <strong>{user.username}</strong> · {canEdit ? 'Administrator' : 'Read-only access'}</span>
        <button className="btn" onClick={onLogout} disabled={loggingOut}>{loggingOut ? 'Signing out…' : 'Sign out'}</button>
        {authError && <p role="alert">{authError}</p>}
      </div>

      {canEdit && <nav className="topbar session-actions" aria-label="Policy views">
        <button className={`btn${!deletedView ? ' btn-primary' : ''}`} aria-pressed={!deletedView} disabled={mutating}
          onClick={() => changeView(false)}>Active policies</button>
        <button className={`btn${deletedView ? ' btn-primary' : ''}`} aria-pressed={deletedView} disabled={mutating}
          onClick={() => changeView(true)}>Deleted policies</button>
      </nav>}
      {message && <p role="status" className="topbar">{message}</p>}

      {canEdit && !deletedView && <details style={{ padding: '1rem 1.5rem', borderBottom: '1px solid #ddd' }}>
        <summary>Import policies from CSV</summary>
        <PolicyImport onImported={() => refresh()} />
      </details>}

      <div className="shell">
        <PolicyList
          deletedView={deletedView}
          canEdit={canEdit && !deletedView}
          policies={policies}
          selectedId={selectedId}
          onSelect={handleSelect}
          onAddNew={handleAddNew}
          onSearch={handleSearch}
          onSort={handleSort}
          onRetry={() => refresh()}
          sortDirection={sortDirection}
          isFiltered={isFiltered}
          loading={loading}
          loadError={loadError}
        />
        <PolicyDetail
          key={`${deletedView}-${mode === 'new' ? 'new' : selectedId}`}
          canEdit={canEdit}
          onRestore={handleRestore}
          mode={mode}
          policy={selectedPolicy}
          onCreate={handleCreate}
          onUpdate={handleUpdate}
          onDelete={handleDelete}
          onCancel={handleCancel}
        />
      </div>
    </div>
  )
}
