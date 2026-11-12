import { useEffect, useState } from 'react'
import { ApiError, listClaims } from '../api.ts'
import { StatusBadge } from '../components/StatusBadge.tsx'
import { formatDate, formatDateTime, formatMoney, searchClaims } from '../format.ts'
import { STATUS_FILTERS, seesAllClaims } from '../types.ts'
import type { ClaimStatus, ClaimSummary, ListScope, UserInfo } from '../types.ts'

interface ClaimListPageProps {
  user: UserInfo
  onOpen: (id: number) => void
  onNew: () => void
}

interface LoadResult {
  key: string
  claims: ClaimSummary[]
  error: string | null
}

/** The claims list: "My claims" for everyone, plus "All claims" for the claims team and report readers. */
export function ClaimListPage({ user, onOpen, onNew }: ClaimListPageProps) {
  const canSeeAll = seesAllClaims(user.role)
  const [scope, setScope] = useState<ListScope>(canSeeAll ? 'all' : 'mine')
  const [status, setStatus] = useState<ClaimStatus | ''>('')
  const [search, setSearch] = useState('')
  // The last answer from the back end, tagged with the scope and status it was for
  const [result, setResult] = useState<LoadResult>({ key: '', claims: [], error: null })
  const key = `${scope}|${status}`
  const loading = result.key !== key
  const claims = loading ? [] : result.claims
  const error = loading ? null : result.error

  useEffect(() => {
    let current = true
    listClaims(scope, status || undefined)
      .then((rows) => {
        if (current) {
          setResult({ key: `${scope}|${status}`, claims: rows, error: null })
        }
      })
      .catch((caught: unknown) => {
        if (current) {
          const message = caught instanceof ApiError ? caught.message : 'The claims could not be loaded.'
          setResult({ key: `${scope}|${status}`, claims: [], error: message })
        }
      })
    return () => {
      current = false
    }
  }, [scope, status])

  const shown = searchClaims(claims, search)
  // Drafts belong to their owner, so the status filter offers Draft only on "My claims"
  const statusFilters = scope === 'all' ? STATUS_FILTERS.filter((f) => f.value !== 'DRAFT') : STATUS_FILTERS

  function changeScope(next: ListScope) {
    setScope(next)
    if (next === 'all' && status === 'DRAFT') {
      setStatus('')
    }
  }

  return (
    <section className="card">
      <div className="claim-head">
        <h1>Claims</h1>
        {user.role === 'AGENT' && (
          <button type="button" className="btn" onClick={onNew}>
            + New claim
          </button>
        )}
      </div>

      <div className="tabs" role="tablist">
        {canSeeAll && (
          <button type="button" role="tab" aria-selected={scope === 'all'} onClick={() => changeScope('all')}>
            All claims
          </button>
        )}
        <button type="button" role="tab" aria-selected={scope === 'mine'} onClick={() => changeScope('mine')}>
          My claims
        </button>
      </div>

      <div className="toolbar">
        <input
          type="search"
          placeholder="Search by reference, claimant or policy"
          aria-label="Search claims"
          value={search}
          onChange={(e) => setSearch(e.target.value)}
        />
        <select
          aria-label="Filter by status"
          value={status}
          onChange={(e) => setStatus(e.target.value as ClaimStatus | '')}
        >
          <option value="">All statuses</option>
          {statusFilters.map((filter) => (
            <option key={filter.value} value={filter.value}>
              {filter.label}
            </option>
          ))}
        </select>
        <span className="muted">{loading ? 'Loading…' : `${shown.length} of ${claims.length} claims`}</span>
      </div>

      {error && (
        <div className="error" role="alert">
          {error}
        </div>
      )}

      {!loading && !error && shown.length === 0 && <p className="muted">No claims match.</p>}

      {shown.length > 0 && (
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Ref no</th>
                <th>Claimant</th>
                <th>Type</th>
                <th>Policy</th>
                <th>Incident date</th>
                <th className="amount">Amount</th>
                <th>Status</th>
                {scope === 'all' && <th>Agent</th>}
                <th>Last updated</th>
              </tr>
            </thead>
            <tbody>
              {shown.map((claim) => (
                <tr key={claim.id} className="clickable" onClick={() => onOpen(claim.id)}>
                  <td>
                    {/* For the keyboard: the click bubbles up to the row, which opens the claim */}
                    <button type="button" className="link">
                      {claim.refNo}
                    </button>
                  </td>
                  <td>{claim.claimantName ?? '-'}</td>
                  <td>{claim.claimType ?? '-'}</td>
                  <td>{claim.policyNumber ?? '-'}</td>
                  <td>{formatDate(claim.incidentDate)}</td>
                  <td className="amount">{formatMoney(claim.amountClaimed)}</td>
                  <td>
                    <StatusBadge status={claim.status} label={claim.statusLabel} />
                  </td>
                  {scope === 'all' && <td>{claim.createdBy}</td>}
                  <td>{formatDateTime(claim.modifiedOn)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  )
}
