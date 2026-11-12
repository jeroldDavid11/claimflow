/** The roles of ClaimFlow users (same codes as the back end's Role enum). */
export type Role = 'AGENT' | 'CLAIMS_TEAM' | 'REPORT_READER'

/** The stages of a claim (same codes as the back end's ClaimStatus enum). */
export type ClaimStatus = 'DRAFT' | 'UNDER_REVIEW' | 'REWORK' | 'COMPLETED' | 'CANCELLED' | 'DRAFT_DELETED'

/** Which claims a list shows: the user's own, or every submitted claim. */
export type ListScope = 'mine' | 'all'

/** The signed-in user (GET /api/me). */
export interface UserInfo {
  username: string
  displayName: string
  role: Role
  roleLabel: string
}

/** One row of the claims list (GET /api/claims). A new draft may not have its details yet. */
export interface ClaimSummary {
  id: number
  refNo: string
  status: ClaimStatus
  statusLabel: string
  claimType: string | null
  policyNumber: string | null
  claimantName: string | null
  incidentDate: string | null
  amountClaimed: number | null
  createdBy: string
  modifiedOn: string
}

/** The kinds of insurance (same codes as the back end's ClaimType enum). */
export type ClaimType = 'MOTOR' | 'HOME' | 'CONTENTS' | 'TRAVEL' | 'HEALTH'

/** How a third party was involved (same codes as the back end's ThirdPartyRole enum). */
export type ThirdPartyRole = 'WITNESS' | 'OTHER_DRIVER' | 'OTHER_PARTY'

/** The claims team's decision (same codes as the back end's Decision enum). */
export type Decision = 'ACCEPT' | 'REWORK' | 'CANCEL'

/** A person involved in the incident. */
export interface ThirdParty {
  name: string | null
  role: ThirdPartyRole | null
  phone: string | null
  details: string | null
}

/** Something that stops a claim being submitted, tied to a form step and field. */
export interface Problem {
  step: number
  field: string
  message: string
}

/** One row of a claim's history. */
export interface HistoryEntry {
  action: string
  actionLabel: string
  comments: string | null
  actionedBy: string
  actionedOn: string
}

/** The claim form as sent to the back end (POST /api/claims, PUT /api/claims/{id}). */
export interface ClaimFormRequest {
  claimType: ClaimType | null
  policyNumber: string | null
  claimantName: string | null
  claimantEmail: string | null
  claimantPhone: string | null
  incidentDate: string | null
  description: string | null
  amountClaimed: number | null
  policeReportNumber: string | null
  thirdParties: ThirdParty[]
  declarationAccurate: boolean
  declarationConsent: boolean
}

/** A whole claim (GET /api/claims/{id}), with the user's rights, remaining problems and history. */
export interface ClaimDetail extends ClaimFormRequest {
  /** The required documents that have at least one uploaded file. */
  documentsProvided: string[]
  id: number
  refNo: string
  status: ClaimStatus
  statusLabel: string
  createdBy: string
  createdOn: string
  modifiedOn: string
  submittedOn: string | null
  canEdit: boolean
  canDelete: boolean
  canDecide: boolean
  canRequestPayout: boolean
  problems: Problem[]
  history: HistoryEntry[]
}

/** One choice in a list. */
export interface Option<T extends string = string> {
  code: T
  label: string
}

/** The claim form's choices (GET /api/claims/form-options). */
export interface FormOptions {
  claimTypes: Array<Option<ClaimType>>
  thirdPartyRoles: Array<Option<ThirdPartyRole>>
  documents: Array<Option & { claimTypes: ClaimType[] }>
}

/** The statuses a user can filter on, with their labels (deleted drafts are never listed). */
export const STATUS_FILTERS: ReadonlyArray<{ value: ClaimStatus; label: string }> = [
  { value: 'DRAFT', label: 'Draft' },
  { value: 'UNDER_REVIEW', label: 'Under review' },
  { value: 'REWORK', label: 'Rework' },
  { value: 'COMPLETED', label: 'Completed' },
  { value: 'CANCELLED', label: 'Cancelled' },
]

/** Whether a role sees every submitted claim (the claims team and report readers). */
export function seesAllClaims(role: Role): boolean {
  return role !== 'AGENT'
}

/** The stages of a payout (same codes as the back end's PayoutStatus enum). */
export type PayoutStatus = 'DRAFT' | 'UNDER_REVIEW' | 'REWORK' | 'ACCEPTED' | 'CANCELLED' | 'DRAFT_DELETED'

/** What a payout pays for (same codes as the back end's PayoutType enum). */
export type PayoutType = 'REPAIRER' | 'REIMBURSE_CLAIMANT' | 'SETTLEMENT'

/** The documents a payout can need (same codes as the back end's PayoutDocType enum). */
export type PayoutDocType = 'INVOICE' | 'PROOF_OF_PAYMENT' | 'SETTLEMENT_LETTER' | 'BANK_DETAILS'

/** The claims team's decision on one payout document. */
export type DocumentDecision = 'ACCEPTED' | 'NOT_ACCEPTED'

/** One row of a payouts list (GET /api/payouts, GET /api/claims/{id}/payouts). */
export interface PayoutSummary {
  id: number
  refNo: string
  claimId: number
  claimRefNo: string
  claimantName: string | null
  status: PayoutStatus
  statusLabel: string
  payoutType: string | null
  payeeName: string | null
  amount: number | null
  dueDate: string | null
  createdBy: string
  modifiedOn: string
}

/** The payout form as sent to the back end. */
export interface PayoutFormRequest {
  payoutType: PayoutType | null
  payeeName: string | null
  reference: string | null
  amount: number | null
  dueDate: string | null
  bsb: string | null
  accountNumber: string | null
  declarationPayeeChecked: boolean
}

/** One payout document with the claims team's decision. */
export interface PayoutDocumentView {
  documentType: PayoutDocType
  label: string
  decision: DocumentDecision | null
  decisionLabel: string | null
  decidedBy: string | null
  decidedOn: string | null
}

/** A whole payout (GET /api/payouts/{id}). */
export interface PayoutDetail {
  id: number
  refNo: string
  claimId: number
  claimRefNo: string
  claimantName: string | null
  amountClaimed: number | null
  remaining: number
  status: PayoutStatus
  statusLabel: string
  payoutType: PayoutType | null
  payeeName: string | null
  reference: string | null
  amount: number | null
  dueDate: string | null
  bsb: string | null
  accountNumber: string | null
  declarationPayeeChecked: boolean
  documents: PayoutDocumentView[]
  reworkCount: number
  createdBy: string
  createdOn: string
  modifiedOn: string
  submittedOn: string | null
  canEdit: boolean
  canDelete: boolean
  canDecide: boolean
  problems: Problem[]
  history: HistoryEntry[]
}

/** The payout form's choices (GET /api/payouts/form-options). */
export interface PayoutFormOptions {
  payoutTypes: Array<Option<PayoutType>>
  documents: Array<Option<PayoutDocType> & { payoutTypes: PayoutType[] }>
}

/** The payout statuses a user can filter on (deleted drafts are never listed). */
export const PAYOUT_STATUS_FILTERS: ReadonlyArray<{ value: PayoutStatus; label: string }> = [
  { value: 'DRAFT', label: 'Draft' },
  { value: 'UNDER_REVIEW', label: 'Under review' },
  { value: 'REWORK', label: 'Rework' },
  { value: 'ACCEPTED', label: 'Accepted' },
  { value: 'CANCELLED', label: 'Cancelled' },
]

/** A report as the Reports page lists it, with its filter choices (GET /api/reports). */
export interface ReportDefinition {
  code: string
  label: string
  description: string
  statuses: Option[]
  types: Option[]
}

/** What a report column holds. */
export type ReportColumnKind = 'TEXT' | 'MONEY' | 'COUNT'

/** A report's result (GET /api/reports/{code}): cells are already text (dd/mm/yyyy, plain amounts). */
export interface ReportTable {
  report: string
  title: string
  columns: Array<{ label: string; kind: ReportColumnKind }>
  rows: string[][]
}

/** The filters a report runs with; empty text means "not set". */
export interface ReportFilters {
  from: string
  to: string
  status: string
  type: string
}

/** The claims dashboard (GET /api/reports/dashboard): submitted claims only. */
export interface ClaimsDashboard {
  submitted: number
  amountClaimed: number
  awaitingDecision: number
  completed: number
  /** Share sent back at least once, 0 to 1; null when nothing was submitted. */
  reworkRate: number | null
  /** Average days from first submit to accept or cancel; null when nothing was decided. */
  averageDaysToDecision: number | null
  paidOut: number
  byStatus: Array<{ code: string; label: string; count: number; amount: number }>
  byType: Array<{ code: string; label: string; count: number; amountClaimed: number; paidOut: number }>
  byMonth: Array<{ month: string; label: string; count: number; amount: number }>
}

/** An uploaded document file (GET /api/claims/{id}/files, GET /api/payouts/{id}/files). */
export interface FileInfo {
  id: number
  documentType: string
  fileName: string
  contentType: string
  sizeBytes: number
  uploadedBy: string
  uploadedOn: string
  /** Whether the signed-in user may remove it (the owner, while draft or rework). */
  canRemove: boolean
}
