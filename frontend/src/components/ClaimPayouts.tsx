import { useEffect, useState } from 'react'
import { ApiError, listClaimPayouts } from '../api.ts'
import { formatDate, formatMoney } from '../format.ts'
import type { PayoutSummary } from '../types.ts'
import { StatusBadge } from './StatusBadge.tsx'

interface ClaimPayoutsProps {
  claimId: number
  /** Whether the user may request a payout (the back end checks again). */
  canRequest: boolean
  onOpen: (payoutId: number) => void
  onNew: () => void
}

interface LoadResult {
  payouts: PayoutSummary[]
  error: string | null
}

/** The payouts on a completed claim, with "Request payout" for the claim's owner. */
export function ClaimPayouts({ claimId, canRequest, onOpen, onNew }: ClaimPayoutsProps) {
  const [result, setResult] = useState<LoadResult | null>(null)

  useEffect(() => {
    let current = true
    listClaimPayouts(claimId)
      .then((payouts) => {
        if (current) {
          setResult({ payouts, error: null })
        }
      })
      .catch((caught: unknown) => {
        if (current) {
          setResult({ payouts: [], error: caught instanceof ApiError ? caught.message : 'Payouts could not be loaded.' })
        }
      })
    return () => {
      current = false
    }
  }, [claimId])

  return (
    <div className="decision">
      <div className="claim-head">
        <h2>Payouts</h2>
        {canRequest && (
          <button type="button" className="btn" onClick={onNew}>
            + Request payout
          </button>
        )}
      </div>
      {result === null && <p className="muted">Loading…</p>}
      {result?.error && (
        <div className="error" role="alert">
          {result.error}
        </div>
      )}
      {result && !result.error && result.payouts.length === 0 && <p className="muted">No payouts yet.</p>}
      {result && result.payouts.length > 0 && (
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Ref no</th>
                <th>Type</th>
                <th>Payee</th>
                <th className="amount">Amount</th>
                <th>Due</th>
                <th>Status</th>
              </tr>
            </thead>
            <tbody>
              {result.payouts.map((payout) => (
                <tr key={payout.id} className="clickable" onClick={() => onOpen(payout.id)}>
                  <td>
                    {/* For the keyboard: the click bubbles up to the row, which opens the payout */}
                    <button type="button" className="link">
                      {payout.refNo}
                    </button>
                  </td>
                  <td>{payout.payoutType ?? '-'}</td>
                  <td>{payout.payeeName ?? '-'}</td>
                  <td className="amount">{formatMoney(payout.amount)}</td>
                  <td>{formatDate(payout.dueDate)}</td>
                  <td>
                    <StatusBadge status={payout.status} label={payout.statusLabel} />
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  )
}
