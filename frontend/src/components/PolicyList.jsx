const TYPE_LABELS = {
  AUTO: 'Auto',
  HOME: 'Home',
  LIFE: 'Life',
  HEALTH: 'Health',
  COMMERCIAL: 'Commercial'
}

const STATUS_LABELS = {
  ACTIVE: 'Active',
  PENDING: 'Pending',
  RENEWAL_DUE: 'Renewal Due',
  CANCELLED: 'Cancelled',
  CLAIMED: 'Claimed'
}

function formatDate(isoString) {
  if (!isoString) return '—'
  return new Date(isoString).toISOString().slice(0, 10)
}

export default function PolicyList({ policies, selectedId, onSelect, onAddNew }) {
  return (
    <div className="list-pane">
      <div className="list-head">
        <h1>All policies</h1>
        <button className="btn btn-primary" onClick={onAddNew}>+ Add policy</button>
      </div>

      {policies.length === 0 ? (
        <p className="empty-hint">No policies yet. Add one to get started.</p>
      ) : (
        <table>
          <thead>
            <tr>
              <th>Policy</th>
              <th>Customer</th>
              <th>Email</th>
              <th>Type</th>
              <th>Status</th>
              <th className="mono">Created</th>
            </tr>
          </thead>
          <tbody>
            {policies.map((policy) => (
              <tr
                key={policy.id}
                className={policy.id === selectedId ? 'selected' : ''}
                onClick={() => onSelect(policy)}
              >
                <td className="uname">{policy.policyNumber}</td>
                <td className="uname">{policy.customerName}</td>
                <td className="uemail">{policy.email}</td>
                <td><span className="badge">{TYPE_LABELS[policy.policyType] ?? policy.policyType}</span></td>
                <td><span className="badge">{STATUS_LABELS[policy.status] ?? policy.status}</span></td>
                <td className="mono created-cell">{formatDate(policy.createdAt)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </div>
  )
}
