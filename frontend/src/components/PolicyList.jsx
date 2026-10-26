import { useState } from 'react'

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

export default function PolicyList({
  policies, selectedId, onSelect, onAddNew, onSearch, onSort, onRetry,
  sortDirection, isFiltered, loading, loadError, canEdit = false, deletedView = false
}) {
  const [searchField, setSearchField] = useState('policyNumber')
  const [searchValue, setSearchValue] = useState('')

  function handleSubmit(event) {
    event.preventDefault()
    onSearch(searchField, searchValue)
  }

  function handleClear() {
    setSearchValue('')
    onSearch(searchField, '')
  }

  const nextSortDirection = sortDirection === 'asc' ? 'descending' : 'ascending'

  return (
    <div className="list-pane">
      <div className="list-head">
        <h1>{deletedView ? 'Deleted policies' : isFiltered ? 'Search results' : 'All policies'}</h1>
        {canEdit && <button className="btn btn-primary" onClick={onAddNew}>+ Add policy</button>}
      </div>

      <form className="policy-search" onSubmit={handleSubmit} role="search" aria-label="Search policies">
        <div className="field search-field">
          <label htmlFor="policy-search-field">Search by</label>
          <select id="policy-search-field" value={searchField} onChange={(event) => setSearchField(event.target.value)}>
            <option value="policyNumber">Policy number</option>
            <option value="name">Customer name</option>
            <option value="email">Email</option>
          </select>
        </div>
        <div className="field search-value">
          <label htmlFor="policy-search-value">Search text</label>
          <input
            id="policy-search-value"
            type="search"
            value={searchValue}
            onChange={(event) => setSearchValue(event.target.value)}
            placeholder={`Enter ${searchField === 'name' ? 'customer name' : searchField === 'email' ? 'email' : 'policy number'}`}
          />
        </div>
        <button className="btn btn-primary" type="submit">Search</button>
        <button className="btn" type="button" onClick={handleClear} disabled={!searchValue && !isFiltered}>Clear search</button>
      </form>

      {loadError && (
        <div className="list-error" role="alert">
          <p>Unable to load policies. {loadError}</p>
          <button className="btn" onClick={onRetry}>Retry</button>
        </div>
      )}

      <table aria-label="Policies" aria-busy={loading}>
          <thead>
            <tr>
              <th aria-sort={sortDirection === 'asc' ? 'ascending' : sortDirection === 'desc' ? 'descending' : 'none'}>
                <button
                  type="button"
                  className="sort-heading"
                  onClick={onSort}
                  aria-label={`Sort policy number ${nextSortDirection}`}
                  title={`Sort policy number ${nextSortDirection}`}
                >
                  Policy number <span aria-hidden="true">{sortDirection === 'asc' ? '↑' : sortDirection === 'desc' ? '↓' : '↕'}</span>
                </button>
              </th>
              <th>Customer</th>
              <th>Email</th>
              <th>Type</th>
              <th>Status</th>
              <th className="mono">Created</th>
            </tr>
          </thead>
          <tbody>
            {loading || loadError || policies.length === 0 ? (
              <tr className="list-status">
                <td colSpan={6}>
                  <p className="empty-hint" role="status">
                    {loading ? 'Loading policies…' : loadError ? 'Policy list unavailable.' : isFiltered ? 'No policies match your search. Try another value or clear the search.' : deletedView ? 'No deleted policies.' : 'No policies yet.'}
                  </p>
                </td>
              </tr>
            ) : policies.map((policy) => (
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
    </div>
  )
}
