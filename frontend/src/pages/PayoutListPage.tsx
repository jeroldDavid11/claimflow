import { useEffect, useState } from 'react'
import { ApiError, listPayouts } from '../api.ts'
import { StatusBadge } from '../components/StatusBadge.tsx'
import { formatDate, formatDateTime, formatMoney, searchPayouts } from '../format.ts'
import { PAYOUT_STATUS_FILTERS, seesAllClaims } from '../types.ts'
import type { ListScope, PayoutStatus, PayoutSummary, UserInfo } from '../types.ts'

interface PayoutListPageProps {
  user: UserInfo
  onOpen: (id: number) => void
}

interface LoadResult {
  key: string
  payouts: PayoutSummary[]
  error: string | null
}

/**
 * The payouts list: "My payouts" for agents, plus "All payouts" for the claims team and report readers.
 * New payouts are requested from a completed claim.
 */
export function PayoutListPage({ user, onOpen }: PayoutListPageProps) {
  const canSeeAll = seesAllClaims(user.role)
  const [scope, setScope] = useState<ListScope>(canSeeAll ? 'all' : 'mine')
  const [status, setStatus] = useState<PayoutStatus | ''>('')
  const [search, setSearch] = useState('')
  const [result, setResult] = useState<LoadResult>({ key: '', payouts: [], error: null })
  const key = `${scope}|${status}`
  const loading = result.key !== key
  const payouts = loading ? [] : result.payouts
  const error = loading ? null : result.error

  useEffect(() => {
    let current = true
    listPayouts(scope, status || undefined)
      .then((rows) => {
        if (current) {
          setResult({ key: `${scope}|${status}`, payouts: rows, error: null })
        }
      })
      .catch((caught: unknown) => {
        if (current) {
          const message = caught instanceof ApiError ? caught.message : 'The payouts could not be loaded.'
          setResult({ key: `${scope}|${status}`, payouts: [], error: message })
        }
      })
    return () => {
      current = false
    }
  }, [scope, status])

  const shown = searchPayouts(payouts, search)
  // Drafts belong to their owner, so the status filter offers Draft only on "My payouts"
  const statusFilters =
    scope === 'all' ? PAYOUT_STATUS_FILTERS.filter((f) => f.value !== 'DRAFT') : PAYOUT_STATUS_FILTERS

  function changeScope(next: ListScope) {
    setScope(next)
    if (next === 'all' && status === 'DRAFT') {
      setStatus('')
    }
  }

  return (
    <section className="card">
      <h1>Payouts</h1>
      {user.role === 'AGENT' && (
        <p className="muted">To request a payout, open a completed claim and choose “Request payout”.</p>
      )}

      {canSeeAll && (
        <div className="tabs" role="tablist">
          <button type="button" role="tab" aria-selected={scope === 'all'} onClick={() => changeScope('all')}>
            All payouts
          </button>
          <button type="button" role="tab" aria-selected={scope === 'mine'} onClick={() => changeScope('mine')}>
            My payouts
          </button>
        </div>
      )}

      <div className="toolbar">
        <input
          type="search"
          placeholder="Search by reference, claim, claimant or payee"
          aria-label="Search payouts"
          value={search}
          onChange={(e) => setSearch(e.target.value)}
        />
        <select
          aria-label="Filter by status"
          value={status}
          onChange={(e) => setStatus(e.target.value as PayoutStatus | '')}
        >
          <option value="">All statuses</option>
          {statusFilters.map((filter) => (
            <option key={filter.value} value={filter.value}>
              {filter.label}
            </option>
          ))}
        </select>
        <span className="muted">{loading ? 'Loading…' : `${shown.length} of ${payouts.length} payouts`}</span>
      </div>

      {error && (
        <div className="error" role="alert">
          {error}
        </div>
      )}

      {!loading && !error && shown.length === 0 && <p className="muted">No payouts match.</p>}

      {shown.length > 0 && (
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Ref no</th>
                <th>Claim</th>
                <th>Claimant</th>
                <th>Type</th>
                <th>Payee</th>
                <th className="amount">Amount</th>
                <th>Due</th>
                <th>Status</th>
                {scope === 'all' && <th>Agent</th>}
                <th>Last updated</th>
              </tr>
            </thead>
            <tbody>
              {shown.map((payout) => (
                <tr key={payout.id} className="clickable" onClick={() => onOpen(payout.id)}>
                  <td>
                    {/* For the keyboard: the click bubbles up to the row, which opens the payout */}
                    <button type="button" className="link">
                      {payout.refNo}
                    </button>
                  </td>
                  <td>{payout.claimRefNo}</td>
                  <td>{payout.claimantName ?? '-'}</td>
                  <td>{payout.payoutType ?? '-'}</td>
                  <td>{payout.payeeName ?? '-'}</td>
                  <td className="amount">{formatMoney(payout.amount)}</td>
                  <td>{formatDate(payout.dueDate)}</td>
                  <td>
                    <StatusBadge status={payout.status} label={payout.statusLabel} />
                  </td>
                  {scope === 'all' && <td>{payout.createdBy}</td>}
                  <td>{formatDateTime(payout.modifiedOn)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  )
}
