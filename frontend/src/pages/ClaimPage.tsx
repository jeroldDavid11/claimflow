import { useEffect, useState } from 'react'
import {
  ApiError,
  createClaim,
  decideClaim,
  deleteClaim,
  getClaim,
  getFormOptions,
  saveClaim,
  submitClaim,
} from '../api.ts'
import {
  DECISION_STEP,
  emptyForm,
  formatProblems,
  formFromDetail,
  STEPS,
  stepState,
  toRequest,
} from '../claimForm.ts'
import type { FormState } from '../claimForm.ts'
import { useDocumentFiles } from '../useDocumentFiles.ts'
import {
  ChecklistStep,
  ClaimantStep,
  DocumentsStep,
  IncidentStep,
  ThirdPartiesStep,
} from '../components/ClaimSteps.tsx'
import { ClaimPayouts } from '../components/ClaimPayouts.tsx'
import { DecisionPanel } from '../components/DecisionPanel.tsx'
import { StatusBadge } from '../components/StatusBadge.tsx'
import { StepBar } from '../components/StepBar.tsx'
import { formatDateTime } from '../format.ts'
import type { ClaimDetail, Decision, FormOptions, Problem } from '../types.ts'

interface ClaimPageProps {
  /** The claim to open, or null for a new claim. */
  claimId: number | null
  onClose: () => void
  onOpenPayout: (payoutId: number) => void
  onNewPayout: (claimId: number) => void
}

interface Notice {
  kind: 'ok' | 'error'
  text: string
}

/** The message to show for a failed call. */
function messageOf(caught: unknown, fallback: string): string {
  return caught instanceof ApiError ? caught.message : fallback
}

/**
 * One claim, as a step-by-step form: claimant and policy, incident, third parties, documents, agent checklist,
 * and (once submitted) decision and history. The back end decides who may edit, submit, delete or decide.
 */
export function ClaimPage({ claimId, onClose, onOpenPayout, onNewPayout }: ClaimPageProps) {
  // The form's choices; null while loading
  const [options, setOptions] = useState<FormOptions | null>(null)
  const [loadError, setLoadError] = useState<string | null>(null)
  const [detail, setDetail] = useState<ClaimDetail | null>(null)
  const [form, setForm] = useState<FormState>(emptyForm)
  const [dirty, setDirty] = useState(false)
  const [step, setStep] = useState(1)
  // Problems currently pointed out to the user (after Submit, a refused save or a refused decision)
  const [shown, setShown] = useState<Problem[]>([])
  const [submitTried, setSubmitTried] = useState(false)
  const [notice, setNotice] = useState<Notice | null>(null)
  const [busy, setBusy] = useState(false)
  const documentFiles = useDocumentFiles('claim', detail?.id ?? null, {
    setBusy,
    notify: (kind, text) => setNotice({ kind, text }),
    showProblems: setShown,
    reloadParent: async () => {
      if (detail !== null) {
        // Only the saved claim is refreshed: unsaved changes in the form stay as typed
        setDetail(await getClaim(detail.id))
      }
    },
  })

  useEffect(() => {
    let current = true
    Promise.all([getFormOptions(), claimId === null ? Promise.resolve(null) : getClaim(claimId)])
      .then(([formOptions, claim]) => {
        if (!current) {
          return
        }
        setOptions(formOptions)
        setDetail(claim)
        if (claim) {
          setForm(formFromDetail(claim))
          // Submitted claims open on the decision and history, where the latest comment is
          setStep(claim.status === 'DRAFT' ? 1 : DECISION_STEP)
        }
      })
      .catch((caught: unknown) => {
        if (current) {
          setLoadError(messageOf(caught, 'The claim could not be loaded.'))
        }
      })
    return () => {
      current = false
    }
  }, [claimId])

  if (loadError) {
    return (
      <section className="card">
        <div className="error" role="alert">
          {loadError}
        </div>
        <button type="button" className="btn btn-light" onClick={onClose}>
          Back to claims
        </button>
      </section>
    )
  }
  if (!options) {
    return <p className="muted">Loading…</p>
  }

  // A new claim is only reachable by agents; for a saved one the back end says what this user may do
  const canEdit = detail === null || detail.canEdit
  const steps = detail !== null && detail.status !== 'DRAFT' ? STEPS : STEPS.filter((s) => s.step !== DECISION_STEP)
  const remaining = detail?.problems ?? []

  function update(patch: Partial<FormState>) {
    setForm((previous) => ({ ...previous, ...patch }))
    setDirty(true)
  }

  function showProblems(problems: Problem[]) {
    setShown(problems)
    if (problems.length > 0) {
      setStep(problems[0].step)
    }
  }

  /** Saves the form (creating the claim on the first save). Returns the saved claim, or null when refused. */
  async function persist(): Promise<ClaimDetail | null> {
    const typos = formatProblems(form)
    if (typos.length > 0) {
      showProblems(typos)
      setNotice({ kind: 'error', text: 'Please fix the items marked in red, then save again.' })
      return null
    }
    const request = toRequest(form)
    const saved = detail === null ? await createClaim(request) : await saveClaim(detail.id, request)
    setDetail(saved)
    setForm(formFromDetail(saved))
    setDirty(false)
    // After a Submit attempt, keep pointing at what is still missing; otherwise clear the markers
    setShown(submitTried ? saved.problems : [])
    return saved
  }

  async function handleSave() {
    setBusy(true)
    setNotice(null)
    try {
      const saved = await persist()
      if (saved) {
        setNotice({ kind: 'ok', text: `Saved ${saved.refNo}.` })
      }
    } catch (caught) {
      setNotice({ kind: 'error', text: messageOf(caught, 'The claim could not be saved.') })
    } finally {
      setBusy(false)
    }
  }

  async function handleSubmit() {
    setBusy(true)
    setNotice(null)
    try {
      const saved = await persist()
      if (!saved) {
        return
      }
      const submitted = await submitClaim(saved.id)
      setDetail(submitted)
      setForm(formFromDetail(submitted))
      setShown([])
      setSubmitTried(false)
      setStep(DECISION_STEP)
      setNotice({ kind: 'ok', text: `${submitted.refNo} submitted. The claims team has been told.` })
    } catch (caught) {
      if (caught instanceof ApiError && caught.problems.length > 0) {
        setSubmitTried(true)
        showProblems(caught.problems)
        setNotice({ kind: 'error', text: 'Not submitted yet: please fix the steps marked in red.' })
      } else {
        setNotice({ kind: 'error', text: messageOf(caught, 'The claim could not be submitted.') })
      }
    } finally {
      setBusy(false)
    }
  }

  async function handleDecide(decision: Decision, comments: string) {
    if (detail === null) {
      return
    }
    setBusy(true)
    setNotice(null)
    try {
      const decided = await decideClaim(detail.id, decision, comments)
      setDetail(decided)
      setShown([])
      setNotice({ kind: 'ok', text: `${decided.refNo} is now ${decided.statusLabel.toLowerCase()}. The agent has been told.` })
    } catch (caught) {
      if (caught instanceof ApiError && caught.problems.length > 0) {
        setShown(caught.problems)
      }
      setNotice({ kind: 'error', text: messageOf(caught, 'The decision could not be saved.') })
    } finally {
      setBusy(false)
    }
  }

  async function handleDelete() {
    if (detail === null || !window.confirm(`Delete draft ${detail.refNo}? This cannot be undone.`)) {
      return
    }
    setBusy(true)
    try {
      await deleteClaim(detail.id)
      onClose()
    } catch (caught) {
      setNotice({ kind: 'error', text: messageOf(caught, 'The draft could not be deleted.') })
      setBusy(false)
    }
  }

  function handleClose() {
    if (dirty && canEdit && !window.confirm('You have changes that are not saved. Leave anyway?')) {
      return
    }
    onClose()
  }

  const stepProps = { form, update, options, problems: shown }
  const isLastFormStep = step === 5

  return (
    <section className="card claim-page">
      <div className="claim-head">
        <div>
          <h1>
            {detail ? `Claim ${detail.refNo}` : 'New claim'}{' '}
            {detail && <StatusBadge status={detail.status} label={detail.statusLabel} />}
          </h1>
          {detail && (
            <p className="muted claim-meta">
              Agent {detail.createdBy} · created {formatDateTime(detail.createdOn)}
              {detail.submittedOn && <> · submitted {formatDateTime(detail.submittedOn)}</>}
            </p>
          )}
        </div>
        <button type="button" className="btn btn-light" onClick={handleClose}>
          Back to claims
        </button>
      </div>

      <StepBar
        steps={steps}
        current={step}
        stateOf={(s) => (s === DECISION_STEP ? 'todo' : stepState(s, detail !== null, remaining, shown))}
        onSelect={setStep}
      />

      {notice && (
        <div className={notice.kind === 'ok' ? 'notice' : 'error'} role={notice.kind === 'ok' ? 'status' : 'alert'}>
          {notice.text}
        </div>
      )}

      <h2>{STEPS[step - 1].label}</h2>

      {step === DECISION_STEP && detail ? (
        <>
          {detail.status === 'COMPLETED' && (
            <ClaimPayouts
              claimId={detail.id}
              canRequest={detail.canRequestPayout}
              onOpen={onOpenPayout}
              onNew={() => onNewPayout(detail.id)}
            />
          )}
          <DecisionPanel
            subject="claim"
            canDecide={detail.canDecide}
            history={detail.history}
            busy={busy}
            problems={shown}
            onDecide={handleDecide}
          />
        </>
      ) : (
        <form onSubmit={(e) => e.preventDefault()} noValidate>
          {/* The documents step stays enabled so everyone can download; uploads follow the back end's rights */}
          <fieldset className="plain" disabled={step !== 4 && (!canEdit || busy)}>
            {step === 1 && <ClaimantStep {...stepProps} />}
            {step === 2 && <IncidentStep {...stepProps} />}
            {step === 3 && <ThirdPartiesStep {...stepProps} />}
            {step === 4 && (
              <DocumentsStep
                options={options}
                savedType={detail?.claimType ?? null}
                chosenType={form.claimType}
                saved={detail !== null}
                files={documentFiles.files}
                problems={shown}
                canUpload={canEdit}
                busy={busy}
                onUpload={documentFiles.upload}
                onRemove={documentFiles.remove}
                onDownload={documentFiles.download}
              />
            )}
            {step === 5 && <ChecklistStep {...stepProps} />}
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
        {canEdit && isLastFormStep && (
          <button type="button" className="btn" disabled={busy} onClick={handleSubmit}>
            Submit
          </button>
        )}
      </div>
    </section>
  )
}
