import type {
  ClaimDetail,
  ClaimFormRequest,
  ClaimType,
  FormOptions,
  Option,
  Problem,
  ThirdPartyRole,
} from './types.ts'

/** The form steps, in order. Step 6 (decision and history) appears only once a claim has been submitted. */
export const STEPS = [
  { step: 1, label: 'Claimant and policy' },
  { step: 2, label: 'Incident' },
  { step: 3, label: 'Third parties' },
  { step: 4, label: 'Documents' },
  { step: 5, label: 'Agent checklist' },
  { step: 6, label: 'Decision and history' },
] as const

/** The step with the decision and history. */
export const DECISION_STEP = 6

/** Claim types that need a police report number (the back end checks the same on submit). */
export const NEEDS_POLICE_REPORT: ReadonlyArray<ClaimType> = ['MOTOR', 'CONTENTS']

/** A third-party row as typed into the form. */
export interface ThirdPartyRow {
  name: string
  role: ThirdPartyRole | ''
  phone: string
  details: string
}

/** The form as the inputs hold it: text for every box, so an empty box is "". */
export interface FormState {
  claimType: ClaimType | ''
  policyNumber: string
  claimantName: string
  claimantEmail: string
  claimantPhone: string
  incidentDate: string
  description: string
  amountClaimed: string
  policeReportNumber: string
  thirdParties: ThirdPartyRow[]
  declarationAccurate: boolean
  declarationConsent: boolean
}

/** How a step looks in the step bar. */
export type StepState = 'error' | 'done' | 'todo'

/** An empty form, for a new claim. */
export function emptyForm(): FormState {
  return {
    claimType: '',
    policyNumber: '',
    claimantName: '',
    claimantEmail: '',
    claimantPhone: '',
    incidentDate: '',
    description: '',
    amountClaimed: '',
    policeReportNumber: '',
    thirdParties: [],
    declarationAccurate: false,
    declarationConsent: false,
  }
}

/** An empty third-party row. */
export function emptyThirdParty(): ThirdPartyRow {
  return { name: '', role: '', phone: '', details: '' }
}

/** Fills the form from a saved claim. */
export function formFromDetail(detail: ClaimDetail): FormState {
  return {
    claimType: detail.claimType ?? '',
    policyNumber: detail.policyNumber ?? '',
    claimantName: detail.claimantName ?? '',
    claimantEmail: detail.claimantEmail ?? '',
    claimantPhone: detail.claimantPhone ?? '',
    incidentDate: detail.incidentDate ?? '',
    description: detail.description ?? '',
    amountClaimed: detail.amountClaimed === null ? '' : String(detail.amountClaimed),
    policeReportNumber: detail.policeReportNumber ?? '',
    thirdParties: detail.thirdParties.map((row) => ({
      name: row.name ?? '',
      role: row.role ?? '',
      phone: row.phone ?? '',
      details: row.details ?? '',
    })),
    declarationAccurate: detail.declarationAccurate,
    declarationConsent: detail.declarationConsent,
  }
}

/** Turns the form into what the back end expects: empty text becomes null, the amount a number. */
export function toRequest(form: FormState): ClaimFormRequest {
  const text = (value: string) => (value.trim() === '' ? null : value.trim())
  return {
    claimType: form.claimType || null,
    policyNumber: text(form.policyNumber),
    claimantName: text(form.claimantName),
    claimantEmail: text(form.claimantEmail),
    claimantPhone: text(form.claimantPhone),
    incidentDate: form.incidentDate || null,
    description: text(form.description),
    amountClaimed: form.amountClaimed.trim() === '' ? null : Number(form.amountClaimed),
    policeReportNumber: text(form.policeReportNumber),
    thirdParties: form.thirdParties
      .map((row) => ({ name: text(row.name), role: row.role || null, phone: text(row.phone), details: text(row.details) }))
      .filter((row) => row.name !== null || row.role !== null || row.phone !== null || row.details !== null),
    declarationAccurate: form.declarationAccurate,
    declarationConsent: form.declarationConsent,
  }
}

const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/
const PHONE = /^[0-9 +()-]*$/
const POLICY = /^[A-Za-z0-9-]*$/
const AMOUNT = /^\d{1,10}(\.\d{1,2})?$/

/**
 * Format checks run before saving, so a typo is shown on its step rather than as a refused save.
 * (The back end refuses the same values; whether the claim is complete is checked by the back end on submit.)
 */
export function formatProblems(form: FormState): Problem[] {
  const problems: Problem[] = []
  if (!POLICY.test(form.policyNumber.trim())) {
    problems.push({ step: 1, field: 'policyNumber', message: 'Use only letters, digits and dashes.' })
  }
  if (form.claimantEmail.trim() !== '' && !EMAIL.test(form.claimantEmail.trim())) {
    problems.push({ step: 1, field: 'claimantEmail', message: 'Enter an email address like name@example.com.' })
  }
  if (!PHONE.test(form.claimantPhone.trim())) {
    problems.push({ step: 1, field: 'claimantPhone', message: 'Use only digits, spaces, +, ( ) and -.' })
  }
  if (form.amountClaimed.trim() !== '' && !AMOUNT.test(form.amountClaimed.trim())) {
    problems.push({ step: 2, field: 'amountClaimed', message: 'Enter dollars and cents, e.g. 1250.50.' })
  }
  return problems
}

/**
 * How a step shows in the step bar: red when it has a problem being shown (after Submit or a refused save),
 * ticked when the saved claim has nothing missing on it, otherwise plain.
 */
export function stepState(step: number, saved: boolean, remaining: Problem[], shown: Problem[]): StepState {
  if (shown.some((problem) => problem.step === step)) {
    return 'error'
  }
  if (saved && !remaining.some((problem) => problem.step === step)) {
    return 'done'
  }
  return 'todo'
}

/** The message for a field, if one of the shown problems is about it. */
export function problemFor(problems: Problem[], field: string): string | undefined {
  return problems.find((problem) => problem.field === field)?.message
}

/** The documents a claim type needs, in display order. */
export function requiredDocuments(options: FormOptions, claimType: ClaimType | ''): Option[] {
  if (claimType === '') {
    return []
  }
  return options.documents.filter((document) => document.claimTypes.includes(claimType))
}
