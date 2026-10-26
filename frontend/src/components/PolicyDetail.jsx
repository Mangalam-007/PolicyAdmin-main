import { useEffect, useRef, useState } from 'react'

const EMPTY_FORM = {
  policyNumber: '',
  customerName: '',
  email: '',
  policyType: 'AUTO',
  coverageAmount: '',
  premium: '',
  status: 'ACTIVE',
  effectiveDate: '',
  renewalDate: ''
}

function formatDate(isoString) {
  if (!isoString) return '—'
  return new Date(isoString).toISOString().slice(0, 10)
}

export default function PolicyDetail({ mode, policy, onCreate, onUpdate, onDelete, onRestore, onCancel, canEdit = false }) {
  const isNew = mode === 'new'
  const isDeleted = policy?.active === false
  const editable = canEdit && !isDeleted
  const working = useRef(false)
  const [form, setForm] = useState(EMPTY_FORM)
  const [errors, setErrors] = useState([])
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    if (mode === 'new') {
      setForm(EMPTY_FORM)
      return
    }

    if (!policy) {
      setForm(EMPTY_FORM)
      return
    }

    setForm({
      policyNumber: policy.policyNumber ?? '',
      customerName: policy.customerName ?? '',
      email: policy.email ?? '',
      policyType: policy.policyType ?? 'AUTO',
      coverageAmount: policy.coverageAmount ?? '',
      premium: policy.premium ?? '',
      status: policy.status ?? 'ACTIVE',
      effectiveDate: policy.effectiveDate ?? '',
      renewalDate: policy.renewalDate ?? ''
    })
  }, [mode, policy])

  if (mode === 'empty') {
    return (
      <div className="detail">
        <div className="empty-state">
          <p>Select a policy to view its details.</p>
        </div>
      </div>
    )
  }

  if (!isNew && !policy) {
    return (
      <div className="detail">
        <div className="empty-state">
          <p>Select a policy to view its details.</p>
        </div>
      </div>
    )
  }

  function updateField(field, value) {
    setForm((prev) => ({ ...prev, [field]: value }))
  }

  function validate() {
    const problems = []
    if (!form.policyNumber.trim()) problems.push('Policy number is required.')
    if (!form.customerName.trim()) problems.push('Customer name is required.')
    if (!form.email.trim()) problems.push('Email is required.')
    if (!form.coverageAmount || Number(form.coverageAmount) <= 0) problems.push('Coverage amount must be greater than zero.')
    if (!form.premium || Number(form.premium) <= 0) problems.push('Premium must be greater than zero.')
    return problems
  }

  async function handleSave() {
    if (!editable || working.current) return
    const problems = validate()
    if (problems.length > 0) {
      setErrors(problems)
      return
    }
    setErrors([])
    working.current = true
    setSaving(true)
    try {
      if (isNew) {
        await onCreate(form)
      } else {
        await onUpdate(policy.id, form)
      }
    } catch (err) {
      setErrors([err.message])
    } finally {
      working.current = false
      setSaving(false)
    }
  }

  async function handleDelete() {
    if (!editable || working.current) return
    working.current = true
    setErrors([])
    setSaving(true)
    try {
      await onDelete(policy.id)
    } catch (err) {
      setErrors([err.message])
    } finally {
      working.current = false
      setSaving(false)
    }
  }

  async function handleRestore() {
    if (!canEdit || !isDeleted || working.current) return
    working.current = true
    setSaving(true)
    setErrors([])
    try {
      await onRestore(policy.id)
    } catch (err) {
      setErrors([err.message])
    } finally {
      working.current = false
      setSaving(false)
    }
  }

  return (
    <div className="detail">
      <div className="detail-head">
        <p className="eyebrow">{isDeleted ? 'Deleted policy' : isNew ? 'New policy' : canEdit ? 'Edit policy' : 'Policy details'}</p>
        <h2>{isNew ? 'Add a policy' : policy.customerName}</h2>
      </div>

      {errors.length > 0 && (
        <div className="form-errors" role="alert">
          {errors.map((message) => <p key={message}>{message}</p>)}
        </div>
      )}

      {isDeleted && <p>This policy is deleted. Restore it before making changes.</p>}
      {canEdit && isDeleted && <div className="detail-actions">
        <button className="btn btn-primary" onClick={handleRestore} disabled={saving}>
          {saving ? 'Restoring…' : 'Restore policy'}
        </button>
      </div>}

      <fieldset className="read-only-fields" disabled={!editable || saving}>
      <div className="field">
        <label htmlFor="d-policy-number">Policy number</label>
        <input
          id="d-policy-number"
          value={form.policyNumber}
          onChange={(e) => updateField('policyNumber', e.target.value)}
          placeholder="POL-1024"
        />
      </div>

      <div className="field">
        <label htmlFor="d-customer-name">Customer name</label>
        <input
          id="d-customer-name"
          value={form.customerName}
          onChange={(e) => updateField('customerName', e.target.value)}
          placeholder="Jordan Ellis"
        />
      </div>

      <div className="field">
        <label htmlFor="d-email">Email</label>
        <input
          id="d-email"
          type="email"
          value={form.email}
          onChange={(e) => updateField('email', e.target.value)}
          placeholder="jordan.ellis@acme.dev"
        />
      </div>

      <div className="field">
        <label htmlFor="d-policy-type">Policy type</label>
        <select id="d-policy-type" value={form.policyType} onChange={(e) => updateField('policyType', e.target.value)}>
          <option value="AUTO">Auto</option>
          <option value="HOME">Home</option>
          <option value="LIFE">Life</option>
          <option value="HEALTH">Health</option>
          <option value="COMMERCIAL">Commercial</option>
        </select>
      </div>

      <div className="field">
        <label htmlFor="d-coverage-amount">Coverage amount</label>
        <input
          id="d-coverage-amount"
          type="number"
          min="0"
          step="1000"
          value={form.coverageAmount}
          onChange={(e) => updateField('coverageAmount', e.target.value)}
          placeholder="500000"
        />
      </div>

      <div className="field">
        <label htmlFor="d-premium">Premium</label>
        <input
          id="d-premium"
          type="number"
          min="0"
          step="10"
          value={form.premium}
          onChange={(e) => updateField('premium', e.target.value)}
          placeholder="1850"
        />
      </div>

      <div className="field">
        <label htmlFor="d-status">Status</label>
        <select id="d-status" value={form.status} onChange={(e) => updateField('status', e.target.value)}>
          <option value="ACTIVE">Active</option>
          <option value="PENDING">Pending</option>
          <option value="RENEWAL_DUE">Renewal Due</option>
          <option value="CANCELLED">Cancelled</option>
          <option value="CLAIMED">Claimed</option>
        </select>
      </div>

      <div className="field">
        <label htmlFor="d-effective-date">Effective date</label>
        <input
          id="d-effective-date"
          type="date"
          value={form.effectiveDate}
          onChange={(e) => updateField('effectiveDate', e.target.value)}
        />
      </div>

      <div className="field">
        <label htmlFor="d-renewal-date">Renewal date</label>
        <input
          id="d-renewal-date"
          type="date"
          value={form.renewalDate}
          onChange={(e) => updateField('renewalDate', e.target.value)}
        />
      </div>

      {!isNew && (
        <div className="field">
          <label htmlFor="d-created">Created</label>
          <input id="d-created" className="readonly mono" value={formatDate(policy.createdAt)} disabled />
        </div>
      )}

      </fieldset>

      {editable && <div className="detail-actions">
        <button className="btn" onClick={onCancel} disabled={saving}>Cancel</button>
        <button className="btn btn-primary" onClick={handleSave} disabled={saving}>
          {isNew ? 'Create policy' : 'Save changes'}
        </button>
      </div>}

      {editable && !isNew && (
        <div className="danger-zone">
          <p>Removing a policy takes it out of the active list.</p>
          <button className="btn btn-danger btn-block" onClick={handleDelete} disabled={saving}>
            Delete policy
          </button>
        </div>
      )}
    </div>
  )
}
