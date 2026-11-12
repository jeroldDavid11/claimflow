import type {
  PayoutDetail,
  PayoutFormOptions,
  PayoutFormRequest,
  PayoutType,
  Problem,
} from './types.ts'

/** The payout form steps. Step 4 (decision and history) appears only once the payout has been submitted. */
export const PAYOUT_STEPS = [
  { step: 1, label: 'Payout and payee' },
  { step: 2, label: 'Documents' },
  { step: 3, label: 'Agent checklist' },
  { step: 4, label: 'Decision and history' },
] as const

/** The step with the decision and history. */
export const PAYOUT_DECISION_STEP = 4

/** The step with the agent checklist and Submit. */
export const PAYOUT_CHECKLIST_STEP = 3

/** The payout form as the inputs hold it: text for every box, so an empty box is "". */
export interface PayoutFormState {
  payoutType: PayoutType | ''
  payeeName: string
  reference: string
  amount: string
  dueDate: string
  bsb: string
  accountNumber: string
  declarationPayeeChecked: boolean
}

/** An empty form, for a new payout. */
export function emptyPayoutForm(): PayoutFormState {
  return {
    payoutType: '',
    payeeName: '',
    reference: '',
    amount: '',
    dueDate: '',
    bsb: '',
    accountNumber: '',
    declarationPayeeChecked: false,
  }
}

/** Fills the form from a saved payout. */
export function payoutFormFromDetail(detail: PayoutDetail): PayoutFormState {
  return {
    payoutType: detail.payoutType ?? '',
    payeeName: detail.payeeName ?? '',
    reference: detail.reference ?? '',
    amount: detail.amount === null ? '' : String(detail.amount),
    dueDate: detail.dueDate ?? '',
    bsb: detail.bsb ?? '',
    accountNumber: detail.accountNumber ?? '',
    declarationPayeeChecked: detail.declarationPayeeChecked,
  }
}

/** Turns the form into what the back end expects: empty text becomes null, the amount a number. */
export function toPayoutRequest(form: PayoutFormState): PayoutFormRequest {
  const text = (value: string) => (value.trim() === '' ? null : value.trim())
  return {
    payoutType: form.payoutType || null,
    payeeName: text(form.payeeName),
    reference: text(form.reference),
    amount: form.amount.trim() === '' ? null : Number(form.amount),
    dueDate: form.dueDate || null,
    bsb: text(form.bsb),
    accountNumber: text(form.accountNumber),
    declarationPayeeChecked: form.declarationPayeeChecked,
  }
}

const BSB = /^\d{3}-?\d{3}$/
const ACCOUNT = /^\d{0,10}$/
const REFERENCE = /^[A-Za-z0-9 /-]*$/
const AMOUNT = /^\d{1,10}(\.\d{1,2})?$/

/**
 * Format checks run before saving, so a typo is shown on its step rather than as a refused save.
 * (The back end refuses the same values; whether the payout is complete is checked by the back end on submit.)
 */
export function payoutFormatProblems(form: PayoutFormState): Problem[] {
  const problems: Problem[] = []
  if (!REFERENCE.test(form.reference.trim())) {
    problems.push({ step: 1, field: 'reference', message: 'Use only letters, digits, spaces, / and -.' })
  }
  if (form.amount.trim() !== '' && !AMOUNT.test(form.amount.trim())) {
    problems.push({ step: 1, field: 'amount', message: 'Enter dollars and cents, e.g. 1250.50.' })
  }
  if (form.bsb.trim() !== '' && !BSB.test(form.bsb.trim())) {
    problems.push({ step: 1, field: 'bsb', message: 'Enter 6 digits, e.g. 064-000.' })
  }
  if (!ACCOUNT.test(form.accountNumber.trim())) {
    problems.push({ step: 1, field: 'accountNumber', message: 'Use digits only (up to 10).' })
  }
  return problems
}

/** The documents a payout type needs, in display order. */
export function payoutDocuments(options: PayoutFormOptions, payoutType: PayoutType | '') {
  if (payoutType === '') {
    return []
  }
  return options.documents.filter((document) => document.payoutTypes.includes(payoutType))
}
