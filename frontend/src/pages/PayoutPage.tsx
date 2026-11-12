import { useEffect, useState } from 'react'
import {
  ApiError,
  createPayout,
  decidePayout,
  decidePayoutDocument,
  deletePayout,
  getClaim,
  getPayout,
  getPayoutFormOptions,
  savePayout,
  submitPayout,
} from '../api.ts'
import { stepState } from '../claimForm.ts'
import { DecisionPanel } from '../components/DecisionPanel.tsx'
import { PayoutChecklistStep, PayoutDetailsStep, PayoutDocumentsStep } from '../components/PayoutSteps.tsx'
import { StatusBadge } from '../components/StatusBadge.tsx'
import { StepBar } from '../components/StepBar.tsx'
import { formatDateTime, formatMoney } from '../format.ts'
import {
  emptyPayoutForm,
  PAYOUT_CHECKLIST_STEP,
  PAYOUT_DECISION_STEP,
  PAYOUT_STEPS,
  payoutFormatProblems,
  payoutFormFromDetail,
  toPayoutRequest,
} from '../payoutForm.ts'
import type { PayoutFormState } from '../payoutForm.ts'
import { useDocumentFiles } from '../useDocumentFiles.ts'
import type { Decision, DocumentDecision, PayoutDetail, PayoutDocType, PayoutFormOptions, Problem } from '../types.ts'

/** Which payout to show: an existing one, or a new one on a claim. */
export type PayoutTarget = { kind: 'open'; id: number } | { kind: 'new'; claimId: number }

interface PayoutPageProps {
  target: PayoutTarget
  onClose: () => void
}

interface Notice {
  kind: 'ok' | 'error'
  text: string
}

/** The claim a new payout is for, before the payout is first saved. */
interface NewPayoutClaim {
  claimId: number
  claimRefNo: string
  claimantName: string | null
  amountClaimed: number | null
}

/** The message to show for a failed call. */
function messageOf(caught: unknown, fallback: string): string {
  return caught instanceof ApiError ? caught.message : fallback
}

/**
 * One payout, as a step-by-step form: payout and payee, documents (with the claims team's decision on each),
 * agent checklist, and (once submitted) decision and history. The back end decides who may do what.
 */
export function PayoutPage({ target, onClose }: PayoutPageProps) {
  const [options, setOptions] = useState<PayoutFormOptions | null>(null)
  const [newClaim, setNewClaim] = useState<NewPayoutClaim | null>(null)
  const [loadError, setLoadError] = useState<string | null>(null)
  const [detail, setDetail] = useState<PayoutDetail | null>(null)
  const [form, setForm] = useState<PayoutFormState>(emptyPayoutForm)
  const [dirty, setDirty] = useState(false)
  const [step, setStep] = useState(1)
  const [shown, setShown] = useState<Problem[]>([])
  const [submitTried, setSubmitTried] = useState(false)
  const [notice, setNotice] = useState<Notice | null>(null)
  const [busy, setBusy] = useState(false)
  const documentFiles = useDocumentFiles('payout', detail?.id ?? null, {
    setBusy,
    notify: (kind, text) => setNotice({ kind, text }),
    showProblems: setShown,
    reloadParent: async () => {
      if (detail !== null) {
        setDetail(await getPayout(detail.id))
      }
    },
  })

  useEffect(() => {
    let current = true
    const loadPayout = target.kind === 'open' ? getPayout(target.id) : Promise.resolve(null)
    const loadClaim = target.kind === 'new' ? getClaim(target.claimId) : Promise.resolve(null)
    Promise.all([getPayoutFormOptions(), loadPayout, loadClaim])
      .then(([formOptions, payout, claim]) => {
        if (!current) {
          return
        }
        setOptions(formOptions)
        if (payout) {
          setDetail(payout)
          setForm(payoutFormFromDetail(payout))
          setStep(payout.status === 'DRAFT' ? 1 : PAYOUT_DECISION_STEP)
        }
        if (claim) {
          setNewClaim({
            claimId: claim.id,
            claimRefNo: claim.refNo,
            claimantName: claim.claimantName,
            amountClaimed: claim.amountClaimed,
          })
        }
      })
      .catch((caught: unknown) => {
        if (current) {
          setLoadError(messageOf(caught, 'The payout could not be loaded.'))
        }
      })
    return () => {
      current = false
    }
  }, [target])

  if (loadError) {
    return (
      <section className="card">
        <div className="error" role="alert">
          {loadError}
        </div>
        <button type="button" className="btn btn-light" onClick={onClose}>
          Back to payouts
        </button>
      </section>
    )
  }
  if (!options || (detail === null && newClaim === null)) {
    return <p className="muted">Loading…</p>
  }

  // A new payout is offered only on the owner's completed claim; the back end checks again on save
  const canEdit = detail === null || detail.canEdit
  const steps =
    detail !== null && detail.status !== 'DRAFT'
      ? PAYOUT_STEPS
      : PAYOUT_STEPS.filter((s) => s.step !== PAYOUT_DECISION_STEP)
  const remaining = detail?.problems ?? []
  const claimRefNo = detail?.claimRefNo ?? newClaim?.claimRefNo ?? ''
  const claimantName = detail?.claimantName ?? newClaim?.claimantName ?? null
  const amountClaimed = detail ? detail.amountClaimed : (newClaim?.amountClaimed ?? null)
  // Before the first save, nothing else on the claim is known here; the back end works out what is left
  const leftOnClaim = detail ? detail.remaining : (amountClaimed ?? 0)

  function update(patch: Partial<PayoutFormState>) {
    setForm((previous) => ({ ...previous, ...patch }))
    setDirty(true)
  }

  function showProblems(problems: Problem[]) {
    setShown(problems)
    if (problems.length > 0) {
      setStep(problems[0].step)
    }
  }

  /** Saves the form (creating the payout on the first save). Returns the saved payout, or null when refused. */
  async function persist(): Promise<PayoutDetail | null> {
    const typos = payoutFormatProblems(form)
    if (typos.length > 0) {
      showProblems(typos)
      setNotice({ kind: 'error', text: 'Please fix the items marked in red, then save again.' })
      return null
    }
    const request = toPayoutRequest(form)
    let saved: PayoutDetail
    if (detail !== null) {
      saved = await savePayout(detail.id, request)
    } else if (newClaim !== null) {
      saved = await createPayout(newClaim.claimId, request)
    } else {
      return null
    }
    setDetail(saved)
    setForm(payoutFormFromDetail(saved))
    setDirty(false)
    setShown(submitTried ? saved.problems : [])
    return saved
  }

  async function run(action: () => Promise<void>, fallback: string) {
    setBusy(true)
    setNotice(null)
    try {
      await action()
    } catch (caught) {
      setNotice({ kind: 'error', text: messageOf(caught, fallback) })
    } finally {
      setBusy(false)
    }
  }

  function handleSave() {
    return run(async () => {
      const saved = await persist()
      if (saved) {
        setNotice({ kind: 'ok', text: `Saved ${saved.refNo}.` })
      }
    }, 'The payout could not be saved.')
  }

  function handleSubmit() {
    return run(async () => {
      const saved = await persist()
      if (!saved) {
        return
      }
      try {
        const submitted = await submitPayout(saved.id)
        setDetail(submitted)
        setForm(payoutFormFromDetail(submitted))
        setShown([])
        setSubmitTried(false)
        setStep(PAYOUT_DECISION_STEP)
        setNotice({ kind: 'ok', text: `${submitted.refNo} submitted. The claims team has been told.` })
      } catch (caught) {
        if (caught instanceof ApiError && caught.problems.length > 0) {
          setSubmitTried(true)
          showProblems(caught.problems)
          setNotice({ kind: 'error', text: 'Not submitted yet: please fix the steps marked in red.' })
          return
        }
        throw caught
      }
    }, 'The payout could not be submitted.')
  }

  function handleDocumentDecision(documentType: PayoutDocType, decision: DocumentDecision) {
    if (detail === null) {
      return
    }
    return run(async () => {
      setDetail(await decidePayoutDocument(detail.id, documentType, decision))
      setShown([])
    }, 'The document decision could not be saved.')
  }

  function handleDecide(decision: Decision, comments: string) {
    if (detail === null) {
      return
    }
    return run(async () => {
      try {
        const decided = await decidePayout(detail.id, decision, comments)
        setDetail(decided)
        setShown([])
        setNotice({
          kind: 'ok',
          text: `${decided.refNo} is now ${decided.statusLabel.toLowerCase()}. The agent has been told.`,
        })
      } catch (caught) {
        if (caught instanceof ApiError && caught.problems.length > 0) {
          showProblems(caught.problems)
        }
        throw caught
      }
    }, 'The decision could not be saved.')
  }

  function handleDelete() {
    if (detail === null || !window.confirm(`Delete draft ${detail.refNo}? This cannot be undone.`)) {
      return
    }
    return run(async () => {
      await deletePayout(detail.id)
      onClose()
    }, 'The draft could not be deleted.')
  }

  function handleClose() {
    if (dirty && canEdit && !window.confirm('You have changes that are not saved. Leave anyway?')) {
      return
    }
    onClose()
  }

  const stepProps = { form, update, options, problems: shown }

  return (
    <section className="card claim-page">
      <div className="claim-head">
        <div>
          <h1>
            {detail ? `Payout ${detail.refNo}` : 'New payout'}{' '}
            {detail && <StatusBadge status={detail.status} label={detail.statusLabel} />}
          </h1>
          <p className="muted claim-meta">
            Claim {claimRefNo}
            {claimantName && <> · {claimantName}</>} · amount claimed {formatMoney(amountClaimed)}
            {detail && (
              <>
                {' '}
                · agent {detail.createdBy} · created {formatDateTime(detail.createdOn)}
                {detail.submittedOn && <> · submitted {formatDateTime(detail.submittedOn)}</>}
                {detail.reworkCount > 0 && <> · sent back {detail.reworkCount}×</>}
              </>
            )}
          </p>
        </div>
        <button type="button" className="btn btn-light" onClick={handleClose}>
          Back to payouts
        </button>
      </div>

      <StepBar
        steps={steps}
        current={step}
        stateOf={(s) => (s === PAYOUT_DECISION_STEP ? 'todo' : stepState(s, detail !== null, remaining, shown))}
        onSelect={setStep}
      />

      {notice && (
        <div className={notice.kind === 'ok' ? 'notice' : 'error'} role={notice.kind === 'ok' ? 'status' : 'alert'}>
          {notice.text}
        </div>
      )}

      <h2>{PAYOUT_STEPS[step - 1].label}</h2>

      {step === PAYOUT_DECISION_STEP && detail ? (
        <DecisionPanel
          subject="payout"
          canDecide={detail.canDecide}
          history={detail.history}
          busy={busy}
          problems={shown}
          onDecide={handleDecide}
        />
      ) : (
        <form onSubmit={(e) => e.preventDefault()} noValidate>
          {/* The documents step stays enabled for the claims team's per-document buttons */}
          <fieldset className="plain" disabled={step !== 2 && (!canEdit || busy)}>
            {step === 1 && <PayoutDetailsStep {...stepProps} remaining={leftOnClaim} />}
            {step === 2 && (
              <PayoutDocumentsStep
                options={options}
                detail={detail}
                chosenType={form.payoutType}
                files={documentFiles.files}
                problems={shown}
                canUpload={canEdit && detail !== null}
                busy={busy}
                onUpload={documentFiles.upload}
                onRemove={documentFiles.remove}
                onDownload={documentFiles.download}
                onDecide={handleDocumentDecision}
              />
            )}
            {step === PAYOUT_CHECKLIST_STEP && <PayoutChecklistStep {...stepProps} />}
          </fieldset>
        </form>
      )}

      <div className="actions claim-actions">
        {step > 1 && (
          <button type="button" className="btn btn-light" onClick={() => setStep(step - 1)}>
            Back
          </button>
        )}
        {step < steps.length && (
          <button type="button" className="btn btn-light" onClick={() => setStep(step + 1)}>
            Next
          </button>
        )}
        <span className="spacer" />
        {detail?.canDelete && (
          <button type="button" className="btn btn-danger" disabled={busy} onClick={handleDelete}>
            Delete draft
          </button>
        )}
        {canEdit && (
          <button type="button" className="btn btn-light" disabled={busy} onClick={handleSave}>
            {busy ? 'Working…' : 'Save'}
          </button>
        )}
        {canEdit && step === PAYOUT_CHECKLIST_STEP && (
          <button type="button" className="btn" disabled={busy} onClick={handleSubmit}>
            Submit
          </button>
        )}
      </div>
    </section>
  )
}
