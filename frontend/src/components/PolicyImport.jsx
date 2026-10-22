import { useEffect, useRef, useState } from 'react'
import { previewPolicyImport, commitPolicyImport } from '../api/policyApi.js'

const COLUMNS = [
  ['policyNumber', 'Policy number'],
  ['customerName', 'Customer'],
  ['email', 'Email'],
  ['policyType', 'Type'],
  ['coverageAmount', 'Coverage'],
  ['premium', 'Premium'],
  ['status', 'Status'],
  ['effectiveDate', 'Effective date'],
  ['renewalDate', 'Renewal date']
]

export default function PolicyImport({ onImported }) {
  const [file, setFile] = useState(null)
  const [preview, setPreview] = useState(null)
  const [result, setResult] = useState(null)
  const [error, setError] = useState(null)
  const [busy, setBusy] = useState(null)
  const [expired, setExpired] = useState(false)
  const working = useRef(false)
  const previewRequest = useRef(null)

  useEffect(() => () => previewRequest.current?.abort(), [])

  useEffect(() => {
    if (!preview) return
    const remaining = Date.parse(preview.expiresAt) - Date.now()
    setExpired(remaining <= 0)
    if (remaining <= 0) return
    const timer = setTimeout(() => setExpired(true), remaining)
    return () => clearTimeout(timer)
  }, [preview])

  function handleFileChange(event) {
    setFile(event.target.files?.[0] ?? null)
    setPreview(null)
    setResult(null)
    setError(null)
    setExpired(false)
  }

  async function handlePreview(event) {
    event.preventDefault()
    if (!file || working.current) return
    working.current = true
    setBusy('preview')
    setError(null)
    setPreview(null)
    setResult(null)
    const request = new AbortController()
    previewRequest.current = request
    try {
      setPreview(await previewPolicyImport(file, { signal: request.signal }))
    } catch (err) {
      if (!request.signal.aborted) setError(err.message)
    } finally {
      working.current = false
      if (!request.signal.aborted) setBusy(null)
    }
  }

  async function handleCommit() {
    if (!preview?.canImport || expired || result || working.current) return
    working.current = true
    setBusy('commit')
    setError(null)
    try {
      const committed = await commitPolicyImport(preview.importId)
      setResult(committed)
      // Keep the successful result even if refreshing the policy list fails.
      try {
        await onImported?.(committed)
      } catch {
        setError('Import succeeded, but the policy list could not refresh. Reload the list.')
      }
    } catch (err) {
      setError(err.message)
    } finally {
      working.current = false
      setBusy(null)
    }
  }

  function handleDownloadPreview() {
    if (!preview) return

    // Quote every value and escape embedded quotes to preserve CSV field boundaries.
    const quote = (value) => `"${String(value ?? '').replaceAll('"', '""')}"`
    const lines = [
      COLUMNS.map(([field]) => quote(field)).join(','),
      ...preview.rows.map((row) => COLUMNS.map(([field]) => quote(row.values[field])).join(','))
    ]
    const blob = new Blob(['\uFEFF', lines.join('\r\n'), '\r\n'], { type: 'text/csv;charset=utf-8' })
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = 'policy-import-preview.csv'
    document.body.appendChild(link)
    link.click()
    link.remove()
    setTimeout(() => URL.revokeObjectURL(url), 1000)
  }

  return (
    <section aria-labelledby="policy-import-heading" aria-busy={Boolean(busy)}>
      <h2 id="policy-import-heading">Import policies from CSV</h2>
      <p>Preview your file before saving. Every row must be valid to import.</p>
      <p>UTF-8 CSV, up to 1 MiB and 1,000 rows. Dates use YYYY-MM-DD.</p>
      <details>
        <summary>Required CSV headers</summary>
        <p><code>{COLUMNS.map(([field]) => field).join(',')}</code></p>
      </details>

      <form onSubmit={handlePreview}>
        <div className="field">
          <label htmlFor="policy-csv-file">Policy CSV file</label>
          <input id="policy-csv-file" type="file" accept=".csv,text/csv"
            onChange={handleFileChange} disabled={Boolean(busy)} />
        </div>
        <button className="btn btn-primary" type="submit" disabled={!file || Boolean(busy)}>
          {busy === 'preview' ? 'Validating…' : 'Preview CSV'}
        </button>
      </form>

      {error && <p role="alert">{error}</p>}
      {result && (
        <p role="status">Successfully imported {result.imported} policies. Failed: {result.failed}.</p>
      )}

      {preview && (
        <div>
          <p role="status">
            {preview.summary.total} rows: {preview.summary.valid} valid, {preview.summary.invalid} invalid.
            {!result && ' No policies have been saved from this preview.'}
          </p>
          {!preview.canImport && <p>Fix the invalid rows and preview the corrected file.</p>}
          {expired && !result && <p>Preview expired. Preview the file again before importing.</p>}
          {!expired && !result && (
            <p>Preview expires at {new Date(preview.expiresAt).toLocaleString()}.</p>
          )}
          <button className="btn btn-primary" type="button" onClick={handleCommit}
            disabled={!preview.canImport || expired || Boolean(busy) || Boolean(result)}>
            {busy === 'commit' ? 'Importing…' : result ? 'Imported' : `Import ${preview.summary.total} policies`}
          </button>
          <button className="btn" type="button" onClick={handleDownloadPreview} disabled={Boolean(busy)}>
            Download preview CSV
          </button>
          <p>The download contains all uploaded rows, including invalid rows, in the original policy column format.</p>
          <div style={{ overflowX: 'auto' }}>
            <table aria-label="CSV import preview">
              <thead>
                <tr>
                  <th scope="col">Record</th>
                  {COLUMNS.map(([field, label]) => <th scope="col" key={field}>{label}</th>)}
                  <th scope="col">Validation</th>
                </tr>
              </thead>
              <tbody>
                {preview.rows.map((row) => (
                  <tr key={row.rowNumber}>
                    <td>{row.rowNumber}</td>
                    {COLUMNS.map(([field]) => <td key={field}>{row.values[field]}</td>)}
                    <td>
                      {row.errors.length === 0 ? 'Valid' : (
                        <ul>
                          {row.errors.map((item, index) => (
                            <li key={`${item.field}-${index}`}>{item.field}: {item.message}</li>
                          ))}
                        </ul>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </section>
  )
}
