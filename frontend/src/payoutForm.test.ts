import { describe, expect, it } from 'vitest'
import {
  emptyPayoutForm,
  payoutDocuments,
  payoutFormatProblems,
  payoutFormFromDetail,
  toPayoutRequest,
} from './payoutForm.ts'
import type { PayoutDetail, PayoutFormOptions } from './types.ts'

const options: PayoutFormOptions = {
  payoutTypes: [{ code: 'REPAIRER', label: 'Pay a repairer or supplier' }],
  documents: [
    { code: 'INVOICE', label: 'Invoice or quote', payoutTypes: ['REPAIRER', 'REIMBURSE_CLAIMANT'] },
    { code: 'SETTLEMENT_LETTER', label: 'Signed settlement acceptance', payoutTypes: ['SETTLEMENT'] },
    { code: 'BANK_DETAILS', label: 'Payee bank details', payoutTypes: ['REPAIRER', 'SETTLEMENT'] },
  ],
}

describe('toPayoutRequest', () => {
  it('turns empty boxes into null, trims text and sends the amount as a number', () => {
    const request = toPayoutRequest({ ...emptyPayoutForm(), payeeName: ' Smash Repairs ', amount: '450.5' })
    expect(request.payeeName).toBe('Smash Repairs')
    expect(request.amount).toBe(450.5)
    expect(request.payoutType).toBeNull()
    expect(request.bsb).toBeNull()
    expect(request.dueDate).toBeNull()
  })
})

describe('payoutFormFromDetail', () => {
  it('fills the boxes', () => {
    const detail = {
      payoutType: 'REPAIRER',
      payeeName: 'Coastal Roofing',
      reference: null,
      amount: 18400,
      dueDate: '2026-12-15',
      bsb: '034-002',
      accountNumber: '98765432',
      declarationPayeeChecked: true,
      documents: [
        { documentType: 'INVOICE', decision: 'ACCEPTED' },
        { documentType: 'BANK_DETAILS', decision: 'NOT_ACCEPTED' },
      ],
    } as unknown as PayoutDetail
    const form = payoutFormFromDetail(detail)
    expect(form.reference).toBe('')
    expect(form.amount).toBe('18400')
    expect(form.bsb).toBe('034-002')
  })
})

describe('payoutFormatProblems', () => {
  it('finds nothing wrong with an empty form', () => {
    expect(payoutFormatProblems(emptyPayoutForm())).toEqual([])
  })
  it('accepts a BSB with or without its dash', () => {
    expect(payoutFormatProblems({ ...emptyPayoutForm(), bsb: '064000' })).toEqual([])
    expect(payoutFormatProblems({ ...emptyPayoutForm(), bsb: '064-000' })).toEqual([])
  })
  it('flags a bad reference, amount, BSB and account number', () => {
    const problems = payoutFormatProblems({
      ...emptyPayoutForm(),
      reference: 'INV#1',
      amount: 'lots',
      bsb: '06-4000',
      accountNumber: '12 34',
    })
    expect(problems.map((p) => p.field)).toEqual(['reference', 'amount', 'bsb', 'accountNumber'])
  })
})

describe('payoutDocuments', () => {
  it('lists the documents a payout type needs', () => {
    expect(payoutDocuments(options, 'REPAIRER').map((d) => d.code)).toEqual(['INVOICE', 'BANK_DETAILS'])
    expect(payoutDocuments(options, 'SETTLEMENT').map((d) => d.code)).toEqual(['SETTLEMENT_LETTER', 'BANK_DETAILS'])
  })
  it('lists nothing before a payout type is chosen', () => {
    expect(payoutDocuments(options, '')).toEqual([])
  })
})
