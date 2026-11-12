import type {
  ClaimDetail,
  ClaimFormRequest,
  ClaimStatus,
  ClaimSummary,
  Decision,
  DocumentDecision,
  FileInfo,
  FormOptions,
  ListScope,
  PayoutDetail,
  PayoutDocType,
  PayoutFormOptions,
  PayoutFormRequest,
  PayoutStatus,
  PayoutSummary,
  ClaimsDashboard,
  Problem,
  ReportDefinition,
  ReportFilters,
  ReportTable,
  UserInfo,
} from './types.ts'
import { fileNameFrom, reportParams } from './reports.ts'

/** An error from the back end, with its HTTP status, a message that is safe to show, and what to fix (422). */
export class ApiError extends Error {
  readonly status: number
  readonly problems: Problem[]

  constructor(status: number, message: string, problems: Problem[] = []) {
    super(message)
    this.status = status
    this.problems = problems
  }
}

const CSRF_COOKIE = 'XSRF-TOKEN'
const CSRF_HEADER = 'X-XSRF-TOKEN'

/** Reads a cookie by name, or returns null. */
export function readCookie(cookies: string, name: string): string | null {
  for (const part of cookies.split(';')) {
    const [key, ...rest] = part.trim().split('=')
    if (key === name) {
      return decodeURIComponent(rest.join('='))
    }
  }
  return null
}

/** Returns the CSRF token, asking the back end for a fresh cookie when there is none. */
async function csrfToken(): Promise<string> {
  let token = readCookie(document.cookie, CSRF_COOKIE)
  if (!token) {
    await fetch('/api/csrf', { credentials: 'same-origin' })
    token = readCookie(document.cookie, CSRF_COOKIE)
  }
  if (!token) {
    throw new ApiError(0, 'Could not reach ClaimFlow. Please refresh the page.')
  }
  return token
}

/** Sends a change (POST) with the CSRF header. */
async function post(path: string, body?: URLSearchParams): Promise<Response> {
  return fetch(path, {
    method: 'POST',
    credentials: 'same-origin',
    headers: { [CSRF_HEADER]: await csrfToken() },
    body,
  })
}

/** Sends JSON (or nothing) with the CSRF header. */
async function send(method: 'POST' | 'PUT' | 'DELETE', path: string, body?: unknown): Promise<Response> {
  const headers: Record<string, string> = { [CSRF_HEADER]: await csrfToken() }
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json'
  }
  return fetch(path, {
    method,
    credentials: 'same-origin',
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
  })
}

/** Reads a JSON answer, or throws the back end's error. */
async function readJson<T>(response: Response): Promise<T> {
  if (!response.ok) {
    throw await errorFrom(response)
  }
  return (await response.json()) as T
}

/** Reads the back end's generic error message (and any problems to fix), or a fallback. */
async function errorFrom(response: Response): Promise<ApiError> {
  try {
    const body = (await response.json()) as { message?: string; problems?: Problem[] }
    return new ApiError(response.status, body.message ?? 'Something went wrong.', body.problems ?? [])
  } catch {
    return new ApiError(response.status, 'Something went wrong.')
  }
}

/** The signed-in user, or null when signed out. */
export async function getMe(): Promise<UserInfo | null> {
  const response = await fetch('/api/me', { credentials: 'same-origin' })
  if (response.status === 401) {
    return null
  }
  if (!response.ok) {
    throw await errorFrom(response)
  }
  return (await response.json()) as UserInfo
}

/** Signs in. Returns false for a wrong user name or password. */
export async function login(username: string, password: string): Promise<boolean> {
  const form = new URLSearchParams({ username, password })
  let response = await post('/api/login', form)
  if (response.status === 403) {
    // The CSRF cookie was out of date (e.g. after signing out): get a new one and try once more
    document.cookie = `${CSRF_COOKIE}=; Max-Age=0; Path=/`
    response = await post('/api/login', form)
  }
  if (response.status === 401) {
    return false
  }
  if (!response.ok) {
    throw await errorFrom(response)
  }
  return true
}

/** Signs out. */
export async function logout(): Promise<void> {
  await post('/api/logout')
}

/** Lists claims: the user's own, or every submitted claim, optionally of one status. */
export async function listClaims(scope: ListScope, status?: ClaimStatus): Promise<ClaimSummary[]> {
  const params = new URLSearchParams({ scope })
  if (status) {
    params.set('status', status)
  }
  const response = await fetch(`/api/claims?${params.toString()}`, { credentials: 'same-origin' })
  if (!response.ok) {
    throw await errorFrom(response)
  }
  return (await response.json()) as ClaimSummary[]
}

/** The claim form's choices: claim types, third-party roles and required documents. */
export async function getFormOptions(): Promise<FormOptions> {
  return readJson(await fetch('/api/claims/form-options', { credentials: 'same-origin' }))
}

/** One claim. */
export async function getClaim(id: number): Promise<ClaimDetail> {
  return readJson(await fetch(`/api/claims/${id}`, { credentials: 'same-origin' }))
}

/** Starts a new draft claim; the answer carries its reference number. */
export async function createClaim(form: ClaimFormRequest): Promise<ClaimDetail> {
  return readJson(await send('POST', '/api/claims', form))
}

/** Saves a draft or rework claim. */
export async function saveClaim(id: number, form: ClaimFormRequest): Promise<ClaimDetail> {
  return readJson(await send('PUT', `/api/claims/${id}`, form))
}

/** Submits a claim for review. A 422 ApiError carries the problems to fix. */
export async function submitClaim(id: number): Promise<ClaimDetail> {
  return readJson(await send('POST', `/api/claims/${id}/submit`))
}

/** Records the claims team's decision. */
export async function decideClaim(id: number, decision: Decision, comments: string): Promise<ClaimDetail> {
  return readJson(await send('POST', `/api/claims/${id}/decision`, { decision, comments }))
}

/** Deletes a draft. */
export async function deleteClaim(id: number): Promise<void> {
  const response = await send('DELETE', `/api/claims/${id}`)
  if (!response.ok) {
    throw await errorFrom(response)
  }
}

/** Lists payouts: the user's own, or every submitted payout, optionally of one status. */
export async function listPayouts(scope: ListScope, status?: PayoutStatus): Promise<PayoutSummary[]> {
  const params = new URLSearchParams({ scope })
  if (status) {
    params.set('status', status)
  }
  return readJson(await fetch(`/api/payouts?${params.toString()}`, { credentials: 'same-origin' }))
}

/** The payouts on one claim that the user may see. */
export async function listClaimPayouts(claimId: number): Promise<PayoutSummary[]> {
  return readJson(await fetch(`/api/claims/${claimId}/payouts`, { credentials: 'same-origin' }))
}

/** The payout form's choices: payout types and documents. */
export async function getPayoutFormOptions(): Promise<PayoutFormOptions> {
  return readJson(await fetch('/api/payouts/form-options', { credentials: 'same-origin' }))
}

/** One payout. */
export async function getPayout(id: number): Promise<PayoutDetail> {
  return readJson(await fetch(`/api/payouts/${id}`, { credentials: 'same-origin' }))
}

/** Starts a new draft payout on a completed claim. */
export async function createPayout(claimId: number, form: PayoutFormRequest): Promise<PayoutDetail> {
  return readJson(await send('POST', `/api/claims/${claimId}/payouts`, form))
}

/** Saves a draft or rework payout. */
export async function savePayout(id: number, form: PayoutFormRequest): Promise<PayoutDetail> {
  return readJson(await send('PUT', `/api/payouts/${id}`, form))
}

/** Submits a payout for review. A 422 ApiError carries the problems to fix. */
export async function submitPayout(id: number): Promise<PayoutDetail> {
  return readJson(await send('POST', `/api/payouts/${id}/submit`))
}

/** Records the claims team's decision on one payout document. */
export async function decidePayoutDocument(
  id: number,
  documentType: PayoutDocType,
  decision: DocumentDecision,
): Promise<PayoutDetail> {
  return readJson(await send('POST', `/api/payouts/${id}/documents/${documentType}/decision`, { decision }))
}

/** Records the claims team's decision on a payout. */
export async function decidePayout(id: number, decision: Decision, comments: string): Promise<PayoutDetail> {
  return readJson(await send('POST', `/api/payouts/${id}/decision`, { decision, comments }))
}

/** Deletes a draft payout. */
export async function deletePayout(id: number): Promise<void> {
  const response = await send('DELETE', `/api/payouts/${id}`)
  if (!response.ok) {
    throw await errorFrom(response)
  }
}

/** The reports and their filter choices (claims team and report readers only). */
export async function getReportDefinitions(): Promise<ReportDefinition[]> {
  return readJson(await fetch('/api/reports', { credentials: 'same-origin' }))
}

/** Runs a report. */
export async function runReport(code: string, filters: ReportFilters): Promise<ReportTable> {
  const params = reportParams(filters)
  return readJson(await fetch(`/api/reports/${code}?${params.toString()}`, { credentials: 'same-origin' }))
}

/** Exports a report as CSV (logged by the back end). Returns the file and its name. */
export async function exportReport(code: string, filters: ReportFilters): Promise<{ file: Blob; fileName: string }> {
  const params = reportParams(filters)
  const response = await send('POST', `/api/reports/${code}/export?${params.toString()}`)
  if (!response.ok) {
    throw await errorFrom(response)
  }
  const fileName = fileNameFrom(response.headers.get('Content-Disposition'), `ClaimFlow-${code}.csv`)
  return { file: await response.blob(), fileName }
}

/** The claims dashboard for a date range ("" = no limit). */
export async function getClaimsDashboard(from: string, to: string): Promise<ClaimsDashboard> {
  const params = reportParams({ from, to, status: '', type: '' })
  return readJson(await fetch(`/api/reports/dashboard?${params.toString()}`, { credentials: 'same-origin' }))
}

/** A claim's uploaded files. */
export async function listClaimFiles(claimId: number): Promise<FileInfo[]> {
  return readJson(await fetch(`/api/claims/${claimId}/files`, { credentials: 'same-origin' }))
}

/** A payout's uploaded files. */
export async function listPayoutFiles(payoutId: number): Promise<FileInfo[]> {
  return readJson(await fetch(`/api/payouts/${payoutId}/files`, { credentials: 'same-origin' }))
}

/** Uploads a file (multipart, with the CSRF header). A 422 ApiError says why a file was refused. */
async function uploadTo(path: string, documentType: string, file: File): Promise<FileInfo> {
  const body = new FormData()
  body.append('documentType', documentType)
  body.append('file', file)
  return readJson(
    await fetch(path, {
      method: 'POST',
      credentials: 'same-origin',
      headers: { [CSRF_HEADER]: await csrfToken() },
      body,
    }),
  )
}

/** Uploads a file for a claim document. */
export function uploadClaimFile(claimId: number, documentType: string, file: File): Promise<FileInfo> {
  return uploadTo(`/api/claims/${claimId}/files`, documentType, file)
}

/** Uploads a file for a payout document. */
export function uploadPayoutFile(payoutId: number, documentType: string, file: File): Promise<FileInfo> {
  return uploadTo(`/api/payouts/${payoutId}/files`, documentType, file)
}

/** Downloads a file (the back end records the download). */
export async function downloadFile(id: number): Promise<{ file: Blob; fileName: string }> {
  const response = await fetch(`/api/files/${id}`, { credentials: 'same-origin' })
  if (!response.ok) {
    throw await errorFrom(response)
  }
  return { file: await response.blob(), fileName: fileNameFrom(response.headers.get('Content-Disposition'), 'document') }
}

/** Removes a file (the owner, while draft or rework). */
export async function removeFile(id: number): Promise<void> {
  const response = await send('DELETE', `/api/files/${id}`)
  if (!response.ok) {
    throw await errorFrom(response)
  }
}
