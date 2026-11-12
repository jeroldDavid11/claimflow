import { useState } from 'react'
import { problemFor } from '../claimForm.ts'
import { formatDateTime } from '../format.ts'
import type { Decision, HistoryEntry, Problem } from '../types.ts'
import { Field } from './Field.tsx'

interface DecisionPanelProps {
  /** What is decided on, for the buttons: "claim" or "payout". */
  subject: string
  canDecide: boolean
  history: HistoryEntry[]
  busy: boolean
  problems: Problem[]
  onDecide: (decision: Decision, comments: string) => void
}

/** The last step of a claim or payout: the claims team's decision (when allowed) and the history. */
export function DecisionPanel({ subject, canDecide, history, busy, problems, onDecide }: DecisionPanelProps) {
  const [comments, setComments] = useState('')

  return (
    <div className="decision">
      {canDecide && (
        <div className="decision-box">
          <h2>Decision</h2>
          <Field
            label="Comments"
            problem={problemFor(problems, 'comments')}
            hint="Needed for Rework and Cancel; the agent sees them"
          >
            <textarea rows={3} maxLength={1000} value={comments} onChange={(e) => setComments(e.target.value)} />
          </Field>
          <div className="actions">
            <button type="button" className="btn" disabled={busy} onClick={() => onDecide('ACCEPT', comments)}>
              Accept
            </button>
            <button
              type="button"
              className="btn btn-warning"
              disabled={busy}
              onClick={() => onDecide('REWORK', comments)}
            >
              Send back for rework
            </button>
            <button
              type="button"
              className="btn btn-danger"
              disabled={busy}
              onClick={() => onDecide('CANCEL', comments)}
            >
              Cancel {subject}
            </button>
          </div>
        </div>
      )}

      <h2>History</h2>
      {history.length === 0 ? (
        <p className="muted">No history yet.</p>
      ) : (
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>When</th>
                <th>Action</th>
                <th>By</th>
                <th>Comments</th>
              </tr>
            </thead>
            <tbody>
              {history.map((entry, index) => (
                // History rows have no ID in the API; their order never changes
                <tr key={index}>
                  <td>{formatDateTime(entry.actionedOn)}</td>
                  <td>{entry.actionLabel}</td>
                  <td>{entry.actionedBy}</td>
                  <td className="wrap">{entry.comments ?? ''}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  )
}
