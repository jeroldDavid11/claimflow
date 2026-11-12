import { emptyThirdParty, NEEDS_POLICE_REPORT, problemFor, requiredDocuments } from '../claimForm.ts'
import type { FormState, ThirdPartyRow } from '../claimForm.ts'
import { todayInBrisbane } from '../format.ts'
import type { ClaimType, FileInfo, FormOptions, Problem, ThirdPartyRole } from '../types.ts'
import { DocumentList } from './DocumentList.tsx'
import { Field } from './Field.tsx'

/** What every form step gets. */
interface StepProps {
  form: FormState
  update: (patch: Partial<FormState>) => void
  options: FormOptions
  problems: Problem[]
}

/** Step 1: claim type, policy and claimant. */
export function ClaimantStep({ form, update, options, problems }: StepProps) {
  return (
    <div className="form-grid">
      <Field label="Claim type" problem={problemFor(problems, 'claimType')}>
        <select value={form.claimType} onChange={(e) => update({ claimType: e.target.value as ClaimType | '' })}>
          <option value="">Choose…</option>
          {options.claimTypes.map((type) => (
            <option key={type.code} value={type.code}>
              {type.label}
            </option>
          ))}
        </select>
      </Field>
      <Field label="Policy number" problem={problemFor(problems, 'policyNumber')} hint="e.g. MTR-104552">
        <input maxLength={30} value={form.policyNumber} onChange={(e) => update({ policyNumber: e.target.value })} />
      </Field>
      <Field label="Claimant name" problem={problemFor(problems, 'claimantName')}>
        <input maxLength={100} value={form.claimantName} onChange={(e) => update({ claimantName: e.target.value })} />
      </Field>
      <Field label="Claimant email" problem={problemFor(problems, 'claimantEmail')} hint="Never emailed by ClaimFlow">
        <input
          type="email"
          maxLength={200}
          value={form.claimantEmail}
          onChange={(e) => update({ claimantEmail: e.target.value })}
        />
      </Field>
      <Field label="Claimant phone (optional)" problem={problemFor(problems, 'claimantPhone')}>
        <input
          type="tel"
          maxLength={30}
          value={form.claimantPhone}
          onChange={(e) => update({ claimantPhone: e.target.value })}
        />
      </Field>
    </div>
  )
}

/** Step 2: what happened, when, and how much. */
export function IncidentStep({ form, update, problems }: Omit<StepProps, 'options'>) {
  const needsPolice = form.claimType !== '' && NEEDS_POLICE_REPORT.includes(form.claimType)
  return (
    <div className="form-grid">
      <Field label="Incident date" problem={problemFor(problems, 'incidentDate')}>
        <input
          type="date"
          max={todayInBrisbane()}
          value={form.incidentDate}
          onChange={(e) => update({ incidentDate: e.target.value })}
        />
      </Field>
      <Field label="Amount claimed (AUD)" problem={problemFor(problems, 'amountClaimed')}>
        <input
          inputMode="decimal"
          value={form.amountClaimed}
          onChange={(e) => update({ amountClaimed: e.target.value })}
        />
      </Field>
      <Field
        label={needsPolice ? 'Police report number' : 'Police report number (optional)'}
        problem={problemFor(problems, 'policeReportNumber')}
        hint="Needed for Motor and Contents claims"
      >
        <input
          maxLength={30}
          value={form.policeReportNumber}
          onChange={(e) => update({ policeReportNumber: e.target.value })}
        />
      </Field>
      <div className="form-wide">
        <Field label="What happened" problem={problemFor(problems, 'description')}>
          <textarea
            rows={5}
            maxLength={2000}
            value={form.description}
            onChange={(e) => update({ description: e.target.value })}
          />
        </Field>
      </div>
    </div>
  )
}

/** Step 3: witnesses, other drivers and other people involved (optional rows). */
export function ThirdPartiesStep({ form, update, options, problems }: StepProps) {
  function changeRow(index: number, patch: Partial<ThirdPartyRow>) {
    update({ thirdParties: form.thirdParties.map((row, i) => (i === index ? { ...row, ...patch } : row)) })
  }

  return (
    <div>
      <p className="muted">Add anyone who saw the incident or was involved. Leave empty if there is nobody.</p>
      {form.thirdParties.length > 0 && (
        <div className="table-wrap">
          <table className="edit-table">
            <thead>
              <tr>
                <th>Name</th>
                <th>Role</th>
                <th>Phone</th>
                <th>Details</th>
                <th>
                  <span className="visually-hidden">Remove</span>
                </th>
              </tr>
            </thead>
            <tbody>
              {form.thirdParties.map((row, index) => {
                const problem = problemFor(problems, `thirdParties[${index}]`)
                return (
                  // Rows have no ID until saved, so the position is the key
                  <tr key={index} className={problem ? 'row-invalid' : undefined}>
                    <td>
                      <input
                        aria-label={`Third party ${index + 1} name`}
                        maxLength={100}
                        value={row.name}
                        onChange={(e) => changeRow(index, { name: e.target.value })}
                      />
                      {problem && <small className="field-error">{problem}</small>}
                    </td>
                    <td>
                      <select
                        aria-label={`Third party ${index + 1} role`}
                        value={row.role}
                        onChange={(e) => changeRow(index, { role: e.target.value as ThirdPartyRole | '' })}
                      >
                        <option value="">Choose…</option>
                        {options.thirdPartyRoles.map((role) => (
                          <option key={role.code} value={role.code}>
                            {role.label}
                          </option>
                        ))}
                      </select>
                    </td>
                    <td>
                      <input
                        aria-label={`Third party ${index + 1} phone`}
                        type="tel"
                        maxLength={30}
                        value={row.phone}
                        onChange={(e) => changeRow(index, { phone: e.target.value })}
                      />
                    </td>
                    <td>
                      <input
                        aria-label={`Third party ${index + 1} details`}
                        maxLength={500}
                        value={row.details}
                        onChange={(e) => changeRow(index, { details: e.target.value })}
                      />
                    </td>
                    <td>
                      <button
                        type="button"
                        className="btn btn-light"
                        onClick={() => update({ thirdParties: form.thirdParties.filter((_, i) => i !== index) })}
                      >
                        Remove
                      </button>
                    </td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </div>
      )}
      {form.thirdParties.length < 20 && (
        <button
          type="button"
          className="btn btn-light"
          onClick={() => update({ thirdParties: [...form.thirdParties, emptyThirdParty()] })}
        >
          + Add a third party
        </button>
      )}
    </div>
  )
}

interface DocumentsStepProps {
  options: FormOptions
  /** The claim type as saved (the document list follows the saved type). */
  savedType: ClaimType | null
  /** The claim type as currently chosen on step 1 (maybe not saved yet). */
  chosenType: ClaimType | ''
  saved: boolean
  files: FileInfo[]
  problems: Problem[]
  canUpload: boolean
  busy: boolean
  onUpload: (documentType: string, file: File) => void
  onRemove: (file: FileInfo) => void
  onDownload: (file: FileInfo) => void
}

/** Step 4: the documents the claim type needs, each with its uploaded files. */
export function DocumentsStep({ options, savedType, chosenType, saved, files, problems, ...actions }: DocumentsStepProps) {
  if (!saved) {
    return <p className="muted">Save the claim first; then you can upload its documents here.</p>
  }
  const documents = requiredDocuments(options, savedType ?? '')
  if (documents.length === 0) {
    return <p className="muted">Choose the claim type on step 1 and save, to see the documents it needs.</p>
  }
  return (
    <div className="decision">
      {chosenType !== (savedType ?? '') && (
        <div className="notice">You changed the claim type. Save to update the list of documents it needs.</div>
      )}
      <p className="muted">
        {actions.canUpload
          ? 'Upload each document as a PDF, JPG or PNG file (10 MB at most, up to 5 files per document).'
          : 'Download a file to look at it.'}
      </p>
      <DocumentList documents={documents} files={files} problems={problems} problemPrefix="documentsProvided." {...actions} />
    </div>
  )
}

/** Step 5: the agent's declarations, plus everything still to fix after a Submit. */
export function ChecklistStep({ form, update, problems }: Omit<StepProps, 'options'>) {
  return (
    <div>
      <ul className="check-list">
        <li>
          <label className={problemFor(problems, 'declarationAccurate') ? 'check check-invalid' : 'check'}>
            <input
              type="checkbox"
              checked={form.declarationAccurate}
              onChange={(e) => update({ declarationAccurate: e.target.checked })}
            />
            I have checked the information in this claim and it is true and complete.
          </label>
        </li>
        <li>
          <label className={problemFor(problems, 'declarationConsent') ? 'check check-invalid' : 'check'}>
            <input
              type="checkbox"
              checked={form.declarationConsent}
              onChange={(e) => update({ declarationConsent: e.target.checked })}
            />
            The claimant agreed to this claim being lodged.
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
