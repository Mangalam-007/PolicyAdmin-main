import { useEffect, useState } from 'react'
import PolicyList from './components/PolicyList.jsx'
import PolicyDetail from './components/PolicyDetail.jsx'
import { listPolicies, createPolicy, updatePolicy, deletePolicy } from './api/policyApi.js'

export default function App() {
  const [policies, setPolicies] = useState([])
  const [selectedId, setSelectedId] = useState(null)
  const [mode, setMode] = useState('empty')
  const [loading, setLoading] = useState(true)
  const [loadError, setLoadError] = useState(null)

  useEffect(() => {
    refresh({ selectFirst: true })
  }, [])

  async function refresh({ selectFirst = false, keepId = null } = {}) {
    try {
      const data = await listPolicies()
      setPolicies(data)
      setLoadError(null)

      if (keepId != null && data.some((u) => u.id === keepId)) {
        setSelectedId(keepId)
        setMode('edit')
      } else if (selectFirst && data.length > 0) {
        setSelectedId(data[0].id)
        setMode('edit')
      } else if (data.length === 0) {
        setSelectedId(null)
        setMode('empty')
      }
    } catch (err) {
      setLoadError(err.message)
    } finally {
      setLoading(false)
    }
  }

  function handleSelect(policy) {
    setSelectedId(policy.id)
    setMode('edit')
  }

  function handleAddNew() {
    setSelectedId(null)
    setMode('new')
  }

  function handleCancel() {
    if (policies.length > 0) {
      setSelectedId(policies[0].id)
      setMode('edit')
    } else {
      setSelectedId(null)
      setMode('empty')
    }
  }

  async function handleCreate(form) {
    const created = await createPolicy(form)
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

  const selectedPolicy = policies.find((policy) => policy.id === selectedId) ?? null

  return (
    <div className="app-shell">
      <div className="topbar">
        <div className="wordmark">
          <div className="mark">PN</div>
          <span>PolicyFlow</span>
        </div>
        <div className="count">
          {loading ? 'Loading…' : `${policies.length} policy${policies.length === 1 ? '' : 'ies'}`}
        </div>
      </div>

      {loadError && (
        <div className="banner-error">
          Couldn't reach the API. Is the backend running on port 8080? ({loadError})
        </div>
      )}

      <div className="shell">
        <PolicyList
          policies={policies}
          selectedId={selectedId}
          onSelect={handleSelect}
          onAddNew={handleAddNew}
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
