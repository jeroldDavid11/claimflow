import type { ClaimSummary, PayoutSummary } from './types.ts'

const TIME_ZONE = 'Australia/Brisbane'

const money = new Intl.NumberFormat('en-AU', { style: 'currency', currency: 'AUD' })
const day = new Intl.DateTimeFormat('en-AU', { day: '2-digit', month: '2-digit', year: 'numeric', timeZone: 'UTC' })
const dayTime = new Intl.DateTimeFormat('en-AU', {
  day: '2-digit',
  month: '2-digit',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
  hour12: false,
  timeZone: TIME_ZONE,
})

/** Dollars, e.g. "$4,850.00"; a dash when there is no amount. */
export function formatMoney(amount: number | null): string {
  return amount === null ? '-' : money.format(amount)
}

/** A calendar date ("2026-08-14") as day/month/year, e.g. "14/08/2026"; a dash when there is none. */
export function formatDate(isoDate: string | null): string {
  return isoDate === null ? '-' : day.format(new Date(`${isoDate}T00:00:00Z`))
}

/** Today's date in Brisbane as "yyyy-mm-dd" (the latest incident date allowed). */
export function todayInBrisbane(now: Date = new Date()): string {
  return new Intl.DateTimeFormat('en-CA', { timeZone: TIME_ZONE }).format(now)
}

/** A moment in time as Brisbane day/month/year and 24-hour time, e.g. "02/09/2026, 00:30". */
export function formatDateTime(isoInstant: string): string {
  return dayTime.format(new Date(isoInstant))
}

/** Claims whose reference number, claimant or policy number contains the search text (any case). */
export function searchClaims(claims: ClaimSummary[], text: string): ClaimSummary[] {
  const needle = text.trim().toLowerCase()
  if (!needle) {
    return claims
  }
  return claims.filter((claim) =>
    [claim.refNo, claim.claimantName, claim.policyNumber].some((value) =>
      (value ?? '').toLowerCase().includes(needle),
    ),
  )
}

/** Payouts whose reference, claim reference, claimant or payee contains the search text (any case). */
export function searchPayouts(payouts: PayoutSummary[], text: string): PayoutSummary[] {
  const needle = text.trim().toLowerCase()
  if (!needle) {
    return payouts
  }
  return payouts.filter((payout) =>
    [payout.refNo, payout.claimRefNo, payout.claimantName, payout.payeeName].some((value) =>
      (value ?? '').toLowerCase().includes(needle),
    ),
  )
}

const compactMoney = new Intl.NumberFormat('en-AU', {
  style: 'currency',
  currency: 'AUD',
  notation: 'compact',
  maximumFractionDigits: 1,
})
const percent = new Intl.NumberFormat('en-AU', { style: 'percent', maximumFractionDigits: 1 })

/** Dollars, short, for tiles and chart labels: "$950", "$4.9K", "$78.3K", "$1.2M". */
export function formatCompactMoney(amount: number): string {
  return compactMoney.format(amount)
}

/** A share from 0 to 1 as a percentage, e.g. 0.231 -> "23.1%"; a dash when there is none. */
export function formatPercent(share: number | null): string {
  return share === null ? '-' : percent.format(share)
}
