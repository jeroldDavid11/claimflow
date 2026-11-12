import { problemFor } from '../claimForm.ts'
import { formatDateTime, formatMoney, todayInBrisbane } from '../format.ts'
import { payoutDocuments } from '../payoutForm.ts'
import type { PayoutFormState } from '../payoutForm.ts'
import type {
  DocumentDecision,
  FileInfo,
  PayoutDetail,
  PayoutDocType,
  PayoutFormOptions,
  PayoutType,
  Problem,
} from '../types.ts'
import { DocumentList } from './DocumentList.tsx'
import { Field } from './Field.tsx'

/** What every payout form step gets. */
interface StepProps {
  form: PayoutFormState
  update: (patch: Partial<PayoutFormState>) => void
  options: PayoutFormOptions
  problems: Problem[]
}

/** Step 1: what the payout is for, who is paid, how much, when, and to which account. */
export function PayoutDetailsStep({ form, update, options, problems, remaining }: StepProps & { remaining: number }) {
  return (
    <div className="form-grid">
      <Field label="Payout for" problem={problemFor(problems, 'payoutType')}>
        <select value={form.payoutType} onChange={(e) => update({ payoutType: e.target.value as PayoutType | '' })}>
          <option value="">Choose…</option>
          {options.payoutTypes.map((type) => (
            <option key={type.code} value={type.code}>
              {type.label}
            </option>
          ))}
        </select>
      </Field>
      <Field label="Payee" problem={problemFor(problems, 'payeeName')} hint="The business or person paid">
        <input maxLength={100} value={form.payeeName} onChange={(e) => update({ payeeName: e.target.value })} />
      </Field>
      <Field label="Invoice or reference (optional)" problem={problemFor(problems, 'reference')}>
        <input maxLength={30} value={form.reference} onChange={(e) => update({ reference: e.target.value })} />
      </Field>
      <Field
        label="Amount (AUD)"
        problem={problemFor(problems, 'amount')}
        hint={`${formatMoney(remaining)} left on the claim`}
      >
        <input inputMode="decimal" value={form.amount} onChange={(e) => update({ amount: e.target.value })} />
      </Field>
      <Field label="Due date" problem={problemFor(problems, 'dueDate')}>
        <input
          type="date"
          min={todayInBrisbane()}
          value={form.dueDate}
          onChange={(e) => update({ dueDate: e.target.value })}
        />
      </Field>
      <Field label="BSB" problem={problemFor(problems, 'bsb')} hint="e.g. 064-000">
        <input inputMode="numeric" maxLength={7} value={form.bsb} onChange={(e) => update({ bsb: e.target.value })} />
      </Field>
      <Field label="Account number" problem={problemFor(problems, 'accountNumber')}>
        <input
          inputMode="numeric"
          maxLength={10}
          value={form.accountNumber}
          onChange={(e) => update({ accountNumber: e.target.value })}
        />
      </Field>
    </div>
  )
}

interface DocumentsStepProps {
  options: PayoutFormOptions
  detail: PayoutDetail | null
  /** The payout type as currently chosen on step 1 (maybe not saved yet). */
  chosenType: PayoutType | ''
  files: FileInfo[]
  problems: Problem[]
  canUpload: boolean
  busy: boolean
  onUpload: (documentType: string, file: File) => void
  onRemove: (file: FileInfo) => void
  onDownload: (file: FileInfo) => void
  onDecide: (documentType: PayoutDocType, decision: DocumentDecision) => void
}

/**
 * Step 2: the documents the payout type needs, each with its files. The owner uploads; the claims team accepts or
 * rejects each document (a new file makes it undecided again).
 */
export function PayoutDocumentsStep({ options, detail, chosenType, onDecide, ...rest }: DocumentsStepProps) {
  if (detail === null) {
    return <p className="muted">Save the payout first; then you can upload its documents here.</p>
  }
  const documents = payoutDocuments(options, detail.payoutType ?? '')
  if (documents.length === 0) {
    return <p className="muted">Choose what the payout is for on step 1 and save, to see the documents it needs.</p>
  }

  function decisionCell(code: string) {
    const saved = detail?.documents.find((d) => d.documentType === code)
    if (!saved) {
      return <span className="muted">-</span>
    }
    return (
      <div className="decision-cell">
        {saved.decision ? (
          <span className={`decision-${saved.decision}`}>
            {saved.decisionLabel}
            {saved.decidedBy && saved.decidedOn && (
              <small className="muted block">
                {saved.decidedBy}, {formatDateTime(saved.decidedOn)}
              </small>
            )}
          </span>
        ) : (
          <span className="muted">Not decided</span>
        )}
        {detail?.canDecide && (
          <div className="actions">
            <button
              type="button"
              className="btn btn-light btn-small"
              disabled={rest.busy || saved.decision === 'ACCEPTED'}
              onClick={() => onDecide(saved.documentType, 'ACCEPTED')}
            >
              Accept
            </button>
            <button
              type="button"
              className="btn btn-light btn-small"
              disabled={rest.busy || saved.decision === 'NOT_ACCEPTED'}
              onClick={() => onDecide(saved.documentType, 'NOT_ACCEPTED')}
            >
              Not accepted
            </button>
          </div>
        )}
      </div>
    )
  }

  return (
    <div className="decision">
      {chosenType !== (detail.payoutType ?? '') && (
        <div className="notice">You changed what the payout is for. Save to update the list of documents.</div>
      )}
      <p className="muted">
        {rest.canUpload
          ? 'Upload each document as a PDF, JPG or PNG file. Replace any document the claims team did not accept.'
          : 'Download a file to look at it. The claims team accepts or rejects each document before deciding.'}
      </p>
      <DocumentList documents={documents} problemPrefix="documents." extra={{ heading: 'Decision', cell: decisionCell }} {...rest} />
    </div>
  )
}

/** Step 3: the agent's declaration, plus everything still to fix after a Submit. */
export function PayoutChecklistStep({ form, update, problems }: Omit<StepProps, 'options'>) {
  return (
    <div>
      <ul className="check-list">
        <li>
          <label className={problemFor(problems, 'declarationPayeeChecked') ? 'check check-invalid' : 'check'}>
            <input
              type="checkbox"
              checked={form.declarationPayeeChecked}
              onChange={(e) => update({ declarationPayeeChecked: e.target.checked })}
            />
            I checked the payee name, BSB and account number against the documents.
          </label>
        </li>
      </ul>
      {problems.length > 0 && (
        <div className="error" role="alert">
          <strong>Before you can submit:</strong>
          <ul>
            {problems.map((problem) => (
              <li key={`${problem.step}-${problem.field}`}>
                Step {problem.step}: {problem.message}
              </li>
            ))}
          </ul>
        </div>
      )}
    </div>
  )
}
