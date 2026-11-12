import { describe, expect, it } from 'vitest'
import { readCookie } from './api.ts'
import {
  formatCompactMoney,
  formatDate,
  formatDateTime,
  formatMoney,
  formatPercent,
  searchClaims,
  searchPayouts,
  todayInBrisbane,
} from './format.ts'
import type { ClaimSummary, PayoutSummary } from './types.ts'

function claim(refNo: string, claimantName: string, policyNumber: string): ClaimSummary {
  return {
    id: 1,
    refNo,
    status: 'UNDER_REVIEW',
    statusLabel: 'Under review',
    claimType: 'Motor',
    policyNumber,
    claimantName,
    incidentDate: '2026-10-01',
    amountClaimed: 100,
    createdBy: 'agent1',
    modifiedOn: '2026-10-02T00:00:00Z',
  }
}

describe('formatMoney', () => {
  it('shows Australian dollars with cents', () => {
    expect(formatMoney(4850)).toBe('$4,850.00')
  })
  it('shows a dash when there is no amount', () => {
    expect(formatMoney(null)).toBe('-')
  })
})

describe('formatDate', () => {
  it('shows day/month/year without shifting the day', () => {
    expect(formatDate('2026-08-14')).toBe('14/08/2026')
  })
  it('shows a dash when there is no date', () => {
    expect(formatDate(null)).toBe('-')
  })
})

describe('todayInBrisbane', () => {
  it('is already tomorrow in Brisbane late in the UTC day', () => {
    expect(todayInBrisbane(new Date('2026-11-12T15:00:00Z'))).toBe('2026-11-13')
  })
  it('is the same day early in the UTC day', () => {
    expect(todayInBrisbane(new Date('2026-11-12T01:00:00Z'))).toBe('2026-11-12')
  })
})

describe('formatDateTime', () => {
  it('shows Brisbane time (UTC+10)', () => {
    expect(formatDateTime('2026-09-02T14:30:00Z')).toBe('03/09/2026, 00:30')
  })
})

describe('searchClaims', () => {
  const claims = [claim('CF-000001', 'Olivia Turner', 'MTR-104552'), claim('CF-000002', 'Liam Nguyen', 'HOM-220871')]

  it('returns every claim for blank text', () => {
    expect(searchClaims(claims, '   ')).toHaveLength(2)
  })
  it('matches the claimant in any case', () => {
    expect(searchClaims(claims, 'OLIVIA').map((c) => c.refNo)).toEqual(['CF-000001'])
  })
  it('matches the policy number and reference number', () => {
    expect(searchClaims(claims, 'hom-22').map((c) => c.refNo)).toEqual(['CF-000002'])
    expect(searchClaims(claims, '000001').map((c) => c.refNo)).toEqual(['CF-000001'])
  })
  it('skips a new draft with no claimant or policy yet', () => {
    const draft = { ...claim('CF-000017', 'x', 'y'), claimantName: null, policyNumber: null }
    expect(searchClaims([draft], 'olivia')).toEqual([])
    expect(searchClaims([draft], '17').map((c) => c.refNo)).toEqual(['CF-000017'])
  })
  it('returns nothing when nothing matches', () => {
    expect(searchClaims(claims, 'zzz')).toEqual([])
  })
})

describe('readCookie', () => {
  it('finds a cookie among others', () => {
    expect(readCookie('a=1; XSRF-TOKEN=abc-123; b=2', 'XSRF-TOKEN')).toBe('abc-123')
  })
  it('keeps = signs inside the value', () => {
    expect(readCookie('XSRF-TOKEN=a=b', 'XSRF-TOKEN')).toBe('a=b')
  })
  it('returns null when missing or empty input', () => {
    expect(readCookie('a=1', 'XSRF-TOKEN')).toBeNull()
    expect(readCookie('', 'XSRF-TOKEN')).toBeNull()
  })
})

describe('searchPayouts', () => {
  const payout = (refNo: string, claimRefNo: string, payeeName: string | null): PayoutSummary => ({
    id: 1,
    refNo,
    claimId: 1,
    claimRefNo,
    claimantName: 'Olivia Turner',
    status: 'UNDER_REVIEW',
    statusLabel: 'Under review',
    payoutType: 'Pay a repairer or supplier',
    payeeName,
    amount: 100,
    dueDate: null,
    createdBy: 'agent1',
    modifiedOn: '2026-11-12T00:00:00Z',
  })
  const payouts = [payout('PO-000001', 'CF-000001', 'Brisbane Smash Repairs'), payout('PO-000005', 'CF-000014', null)]

  it('matches the payee, the claim and the payout reference in any case', () => {
    expect(searchPayouts(payouts, 'smash').map((p) => p.refNo)).toEqual(['PO-000001'])
    expect(searchPayouts(payouts, 'cf-000014').map((p) => p.refNo)).toEqual(['PO-000005'])
    expect(searchPayouts(payouts, 'po-00000')).toHaveLength(2)
  })
  it('returns every payout for blank text', () => {
    expect(searchPayouts(payouts, ' ')).toHaveLength(2)
  })
})

describe('formatCompactMoney', () => {
  it('shortens thousands and millions', () => {
    expect(formatCompactMoney(950)).toBe('$950')
    expect(formatCompactMoney(78280.5)).toBe('$78.3K')
    expect(formatCompactMoney(1250000)).toBe('$1.3M')
  })
})

describe('formatPercent', () => {
  it('shows a share as a percentage with one decimal', () => {
    expect(formatPercent(0.231)).toBe('23.1%')
    expect(formatPercent(0)).toBe('0%')
  })
  it('shows a dash when there is no share', () => {
    expect(formatPercent(null)).toBe('-')
  })
})

