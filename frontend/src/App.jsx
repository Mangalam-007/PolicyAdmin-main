import { useCallback, useEffect, useRef, useState } from 'react'
import PolicyList from './components/PolicyList.jsx'
import PolicyDetail from './components/PolicyDetail.jsx'
import PolicyImport from './components/PolicyImport.jsx'
import { listPolicies, createPolicy, updatePolicy, deletePolicy } from './api/policyApi.js'

export default function App() {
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
      const data = await listPolicies(queryRef.current, { signal: request.signal })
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
  }, [])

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
    const created = await createPolicy(form)
    setSelection({ id: created.id, mode: 'edit' })
    await refresh({ keepId: created.id })
  }

  async function handleUpdate(id, form) {
    await updatePolicy(id, form)
    await refresh({ keepId: id })
  }

  async function handleDelete(id) {
    await deletePolicy(id)
    await refresh({ selectFirst: true })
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

      <details style={{ padding: '1rem 1.5rem', borderBottom: '1px solid #ddd' }}>
        <summary>Import policies from CSV</summary>
        <PolicyImport onImported={() => refresh()} />
      </details>

      <div className="shell">
        <PolicyList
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
          key={mode === 'new' ? 'new' : selectedId}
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
