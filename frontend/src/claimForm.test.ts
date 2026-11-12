import { describe, expect, it } from 'vitest'
import {
  emptyForm,
  formatProblems,
  formFromDetail,
  problemFor,
  requiredDocuments,
  stepState,
  toRequest,
} from './claimForm.ts'
import type { ClaimDetail, FormOptions, Problem } from './types.ts'

const options: FormOptions = {
  claimTypes: [{ code: 'MOTOR', label: 'Motor' }],
  thirdPartyRoles: [{ code: 'WITNESS', label: 'Witness' }],
  documents: [
    { code: 'CLAIM_FORM', label: 'Signed claim form', claimTypes: ['MOTOR', 'HOME'] },
    { code: 'POLICE_REPORT', label: 'Police report', claimTypes: ['MOTOR'] },
  ],
}

describe('toRequest', () => {
  it('turns empty boxes into null and trims text', () => {
    const request = toRequest({ ...emptyForm(), claimantName: '  Jo Bloggs ', policyNumber: '   ' })
    expect(request.claimantName).toBe('Jo Bloggs')
    expect(request.policyNumber).toBeNull()
    expect(request.claimType).toBeNull()
    expect(request.incidentDate).toBeNull()
    expect(request.amountClaimed).toBeNull()
  })
  it('sends the amount as a number', () => {
    expect(toRequest({ ...emptyForm(), amountClaimed: '1250.50' }).amountClaimed).toBe(1250.5)
  })
  it('drops blank third-party rows but keeps partly filled ones', () => {
    const request = toRequest({
      ...emptyForm(),
      thirdParties: [
        { name: ' ', role: '', phone: '', details: '' },
        { name: '', role: 'WITNESS', phone: '', details: '' },
      ],
    })
    expect(request.thirdParties).toEqual([{ name: null, role: 'WITNESS', phone: null, details: null }])
  })
})

describe('formFromDetail', () => {
  it('fills empty boxes for missing values and keeps the rest', () => {
    const detail = {
      claimType: 'MOTOR',
      policyNumber: null,
      claimantName: 'Ava',
      claimantEmail: null,
      claimantPhone: null,
      incidentDate: '2026-10-19',
      description: null,
      amountClaimed: 6210,
      policeReportNumber: null,
      thirdParties: [{ name: 'Pat', role: null, phone: null, details: null }],
      declarationAccurate: true,
      declarationConsent: false,
    } as unknown as ClaimDetail
    const form = formFromDetail(detail)
    expect(form.policyNumber).toBe('')
    expect(form.amountClaimed).toBe('6210')
    expect(form.thirdParties).toEqual([{ name: 'Pat', role: '', phone: '', details: '' }])
    expect(form.declarationAccurate).toBe(true)
  })
})

describe('formatProblems', () => {
  it('finds nothing wrong with an empty form', () => {
    expect(formatProblems(emptyForm())).toEqual([])
  })
  it('flags a bad email, phone, policy number and amount on their steps', () => {
    const problems = formatProblems({
      ...emptyForm(),
      claimantEmail: 'not an email',
      claimantPhone: 'call me',
      policyNumber: 'MTR 1',
      amountClaimed: '12.345',
    })
    expect(problems.map((p) => [p.step, p.field])).toEqual([
      [1, 'policyNumber'],
      [1, 'claimantEmail'],
      [1, 'claimantPhone'],
      [2, 'amountClaimed'],
    ])
  })
  it('accepts good values', () => {
    const form = {
      ...emptyForm(),
      claimantEmail: 'a@b.com',
      claimantPhone: '+61 (07) 3000-0000',
      policyNumber: 'MTR-104552',
      amountClaimed: '4850',
    }
    expect(formatProblems(form)).toEqual([])
  })
})

describe('stepState', () => {
  const remaining: Problem[] = [{ step: 2, field: 'description', message: 'Describe what happened.' }]
  it('is red when a shown problem is on the step', () => {
    expect(stepState(2, true, remaining, remaining)).toBe('error')
  })
  it('is ticked when the saved claim has nothing missing on the step', () => {
    expect(stepState(1, true, remaining, [])).toBe('done')
  })
  it('is plain while something is missing, or before the first save', () => {
    expect(stepState(2, true, remaining, [])).toBe('todo')
    expect(stepState(1, false, [], [])).toBe('todo')
  })
})

describe('problemFor', () => {
  it('finds the message for a field', () => {
    const problems: Problem[] = [{ step: 1, field: 'policyNumber', message: 'Enter the policy number.' }]
    expect(problemFor(problems, 'policyNumber')).toBe('Enter the policy number.')
    expect(problemFor(problems, 'claimantName')).toBeUndefined()
  })
})

describe('requiredDocuments', () => {
  it('lists the documents a claim type needs', () => {
    expect(requiredDocuments(options, 'MOTOR').map((d) => d.code)).toEqual(['CLAIM_FORM', 'POLICE_REPORT'])
    expect(requiredDocuments(options, 'HOME').map((d) => d.code)).toEqual(['CLAIM_FORM'])
  })
  it('lists nothing before a claim type is chosen', () => {
    expect(requiredDocuments(options, '')).toEqual([])
  })
})
