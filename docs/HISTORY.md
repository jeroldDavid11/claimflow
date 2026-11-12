# ClaimFlow – history

Newest last. One block per session or part.

## 2026-11-12 – Idea and part 1

**How it started:**
- The idea came up while working on Deceased Estates (`../sida4-deceased-estates`): build a Java version of that app.
- The user chose: Spring Boot, H2 database, React + TypeScript front end, and a different subject from deceased estates.
- I offered 6 subjects (ClaimFlow, LeaseDesk, GrantTrack, ExpensePro, LoanStart, VendorHub). The user picked **ClaimFlow** (insurance claims).
- The user asked for sample data.

**Agreed build plan (5 parts):**
1. Set-up, sign-in and roles, sample data, claims list
2. Claim form (steps), submit, claims team decision, history, emails
3. Payouts
4. Reports and CSV export
5. Document uploads and owner-only rules

**Part 1 – done:**

*Back end*
- Generated with Spring Initializr: Boot 4.1.2, Java 25, Gradle 9.8.2.
- `SecurityConfig`: session sign-in with JSON status codes, `csrf.spa()`, CSP / nosniff / frame DENY / referrer headers, BCrypt.
- Demo users come from `AppProperties`; their `toString` hides the password.
- `GET /api/me`, `GET /api/csrf`.
- `GET /api/claims?scope=mine|all&status=` with role rules in `ClaimService`. Drafts are hidden from "all"; deleted drafts are never shown.
- `GlobalExceptionHandler` returns generic messages.

*Sample data*
- `data.sql` holds 16 claims (CF-000001 to CF-000016).
- 5 claim types and all 6 statuses. agent1 owns 9 (one a deleted draft), agent2 owns 7.

*Front end*
- Sign-in screen; shell with header, side menu (Reports hidden for agents) and footer.
- Claims list: All claims / My claims tabs, search, status filter, badges, en-AU dates, Brisbane time, AUD.
- Payouts and Reports are placeholders.

*Tests*
- Back end: 29 tests (CurrentUser, ClaimService, claims API, sign-in API). Checkstyle is clean.
- Front end: 11 Vitest tests (formatting, search, cookie). oxlint is clean.

*Run-through* (through the Vite proxy)
- Signed out gets 401; a wrong password gets 401.
- agent1 sees 8 claims and gets 403 on all claims.
- claims1 sees 13 claims.
- No passwords appear in the log.

*Problems fixed along the way*
- A Checkstyle long line.
- A test that only failed in the full run: the `csrf()` test helper was polluting the shared context.
- A test picking up the local passwords file.

**Next:** part 2, the claim form. The proposed steps are in `CLAUDE.md`; wait for the user's "go".

## 2026-11-12 – Part 2: claim form

The user said to go ahead ("turn off app and finish the step"). The running app was stopped first.

**Back end**
- `Claim` fields may be empty on a draft. New fields: phone, police report number, third parties
  (`claim_third_party`), documents ticked (`claim_document`), two declarations, submitted date.
- Ref no `CF-000017` style is set from the ID on the first save.
- New `action_history` table: a row for every change (created, saved, submitted, resubmitted, accepted,
  rework, cancelled, draft deleted).
- `ClaimValidator`: submit checks per step (police report for Motor / Contents; documents per claim type;
  incident date not in the future in Brisbane time).
- Endpoints: `GET /api/claims/{id}`, `POST /api/claims`, `PUT /api/claims/{id}`, `POST .../submit`,
  `POST .../decision`, `DELETE /api/claims/{id}`, `GET /api/claims/form-options`.
- Rules: only agents create; only the owner edits (Draft / Rework) and deletes (Draft); only the claims team
  decides (Under review). Rework and cancel need a comment. Other people's claims give 404.
- Emails are written to the log (to the claims team on submit, to the agent on a decision). Never the claimant.
- Sample data: history, documents, declarations and third parties for the existing claims.

**Front end**
- Click a claim to open it. Agents get "+ New claim".
- Step bar: clickable, a tick on complete steps, a red marker on steps with problems after Submit.
- Save works on any step. Submit saves, then the back end re-checks every step.
- Step 6 (after submit): decision buttons for the claims team, and the history.

**Checks**
- Back end: 79 tests (was 29), Checkstyle clean. Front end: 28 tests (was 11), build and oxlint clean.
- Run-through through the Vite proxy with throwaway users: whole flow, every refusal, emails in the log,
  no names / emails / passwords in the log.
- The screens were not clicked through in a browser.

**Bugs found by the new tests and fixed**
- A draft with no claim type crashed the submit check (`Set.of(...).contains(null)`).
- Leaving out the declaration flags gave 400 (Jackson 3 and primitive `boolean`).
- Bad JSON (e.g. an unknown claim type) would have been a 500; it is now a 400.

**Next:** part 3, payouts. Wait for the user's "go".

## 2026-11-12 – Part 3: payouts

The user said "go". The plan followed the Deceased Estates payment request (`DE_Payment`).

**Back end**
- Refactor first: `Problem` and the 404 / 409 / 422 exceptions moved to `com.claimflow.common` for claims and payouts.
- New `payout` table (`PO-000001`): type (repairer / reimburse claimant / cash settlement), payee, reference,
  amount, due date, BSB, account number, declaration, rework count. `payout_document` holds each document with
  the claims team's decision on it.
- Rules:
  - Only the claim's owner requests a payout, and only on a Completed claim.
  - The amount cannot be more than what is left of the amount claimed after the claim's other submitted,
    rework and accepted payouts.
  - The due date cannot be in the past. The BSB is stored as `123-456`.
  - The claims team decides on each document (Accepted / Not accepted) while the payout is under review.
  - Accept needs every required document accepted. Rework and cancel need a comment. Rework adds 1 to the
    rework count.
  - On resubmit, "Not accepted" documents go back to undecided; accepted ones stay.
  - Visibility is the same as for claims (drafts only to their owner; report readers look only).
- History rows carry `payoutId`; the claim's history leaves them out. Emails are logged as in part 2.
- `ClaimDetail.canRequestPayout` tells the front end when to offer "Request payout".
- Sample data: 6 payouts on the 4 completed claims, every status, with document decisions and history.

**Front end**
- Payouts menu: list with All / My payouts tabs, search and status filter.
- Payout page: steps Payout and payee / Documents / Agent checklist / Decision and history. The claims team
  accepts or rejects each document on the Documents step.
- Completed claims show their payouts on step 6, with "+ Request payout" for the owner.
- Shared components pulled out: `Field`, `DecisionPanel` (claims and payouts use the same one).

**Checks**
- Back end: 127 tests (was 79), Checkstyle clean. Front end: 37 tests (was 28), build and oxlint clean.
- Run-through through the Vite proxy with throwaway users: request, early refusals, document decisions, accept
  refused until every document is accepted, rework, resubmit, accept, over-the-limit amount, delete, lists,
  CSRF. Emails in the log; no payee names, BSBs, account numbers or passwords in the log.
- The screens were not clicked through in a browser.

**Next:** part 4, reports and CSV export. Wait for the user's "go".

## 2026-11-12 – Part 4: reports and CSV export

The user said "go please". The plan followed the Deceased Estates reports (four report tabs, CSV export, every
export logged).

**Back end**
- Four reports, for the claims team and report readers only (agents get 403):
  - Claim details: submitted claims; filters: submitted dates, status, claim type.
  - Payout details: submitted payouts, without bank details; filters: submitted dates, status, payout type.
  - Rework requests: every "sent back" for claims and payouts, with the comment and the status now; filters:
    dates sent back, claim or payout.
  - Status summary: count and total per status for claims and payouts; filter: submitted dates.
  - Deceased Estates' fourth report is "Drafts and branch rework". It was replaced by the status summary,
    because other people's drafts are never shown in ClaimFlow.
- Drafts are never in any report. Dates are Brisbane dates (from and to are both included).
- One `ReportTable` (text cells: dd/mm/yyyy, Brisbane times, plain amounts) feeds both the screen and the CSV.
- CSV export is a POST with the CSRF token. File `ClaimFlow-<report>-<yyyyMMdd-HHmmss>.csv` (Brisbane time).
  The file has a byte-order mark, every cell quoted, CRLF line endings, and a CSV-injection guard on text cells.
  `Cache-Control: no-store`.
- Every export is logged in the new `report_export` table (report, filters, row count, who, when) and in the log.
- Queries use Criteria API specifications (`JpaSpecificationExecutor`) for the optional filters.
- New `BadRequestException` (400) for unknown reports, unknown filter values and dates the wrong way round.

**Front end**
- The Reports page replaced the placeholder: report tabs, date / status / type filters, results table
  (amounts shown as dollars), "Download CSV".
- The placeholder page component was removed.

**Checks**
- Back end: 150 tests (was 127), Checkstyle clean. Front end: 44 tests (was 37), build and oxlint clean.
- Run-through through the Vite proxy: every report and filter, agent refused, bad filters 400, export refused
  without CSRF, CSV checked (headers, BOM, rows). The export was logged; no personal data in the log.
- The screens were not clicked through in a browser.

**Next:** part 5, document uploads and owner-only file rules. Wait for the user's "go".

## 2026-11-12 – Claims dashboard (added to part 4)

The user asked for a dashboard about claims on the Reports page.

**Back end**
- `GET /api/reports/dashboard?from&to` (claims team and report readers only), built by `DashboardService`:
  submitted claims, amount claimed, awaiting decision, accepted, rework rate (sent back at least once), average
  days from first submit to accept / cancel, paid out (accepted payouts), and counts / amounts by status, by type
  and by month submitted (Brisbane months, no gaps, at most 24).
- Refactor: the report queries moved to `ReportQueries` and the date check to `DateRange`, shared by reports and
  the dashboard.

**Front end**
- "Dashboard" is the first Reports tab: quick ranges (All time, Last 30 / 90 days, This year) plus from / to;
  7 figure tiles; 4 charts (claims by status, claims per month, claims by type, amount claimed vs paid out by type).
- Charts are plain HTML / CSS (no chart library, so the bundle and the CSP are unchanged), in `Charts.tsx`.
  Following the dataviz guidance: thin bars on one baseline with 4px rounded ends, selective value labels,
  hover and keyboard-focus tooltips, a legend for the two-series chart, a "Show as table" view on every chart,
  the previous figures kept (dimmed) while new ones load.
- Chart colours: the brand teal failed the palette validator's chroma check (reads as grey), so the charts use
  the validated colour-blind-safe pair blue `#2a78d6` / orange `#eb6834` (tokens `--cf-chart-1` / `--cf-chart-2`).
- The app has no dark mode, so the charts are light only.

**Checks**
- Back end: 159 tests (was 150), Checkstyle clean. Every dashboard figure was worked out by hand from `data.sql`
  and matched (e.g. 14.5 days to decision, 23.1% rework, $78,280.50 claimed).
- Front end: 53 tests (was 44), build and oxlint clean.
- Rendered in headless Edge at 1280px and 390px and looked at. Two problems found and fixed: the 7th figure tile
  wrapped onto its own row, and the Reports tab row made the whole page scroll sideways on a phone.

## 2026-11-12 – Lighter, formal look

The user asked for a lighter style (not dark) that feels like a formal business website.
- `theme.css` only (plus the footer text): white header with a thin navy top line, white side menu with a navy
  marker on the current page, soft grey page, navy buttons / headings / current step / tab line, muted-gold accent
  on the decision box, light table headings, status badges as tinted pills with coloured text and outline.
- The old gold / charcoal / teal tokens were replaced by `--cf-primary*`, `--cf-accent`, `--cf-border-strong`,
  `--cf-table-head` and `--cf-status-*-light`. Chart colours did not change.
- Checked in headless Edge (sign-in, claims list, claim, dashboard). Fixed on the way: a stray vertical scroll
  arrow on the tab rows, and the claims table being slightly too wide for its card.

## 2026-11-12 – Part 5: document uploads, design document, README

The user said "go" for part 5 and asked for UML, flowcharts, code flow, colour labels, user responsibilities and
access, and an updated README.

**Back end**
- New `file` package: `DocumentFile` (metadata, `active` flag, SHA-256) and `FileContent` (bytes, loaded only for
  downloads), `FileKind` (PDF / PNG / JPEG by their first bytes), `FileService`, `FileController`.
- Endpoints: `GET/POST /api/claims/{id}/files`, `GET/POST /api/payouts/{id}/files` (multipart `documentType` +
  `file`), `GET /api/files/{id}` (attachment, `no-store`), `DELETE /api/files/{id}`.
- Owner-only rules: only the claim's / payout's agent uploads or removes, only while Draft or Rework; everyone who
  may see it downloads; others get 404. Checks: not empty, at most 10 MB, PDF / JPG / PNG by content, name ending
  matches the content, the document is needed for the type, at most 5 files per document. File names are cleaned.
  Removed files are kept (inactive). History rows for upload, download and removal.
- Documents now follow uploads (the forms no longer tick them). For payouts, a new file makes the document
  undecided; submitting is refused while a document is still "not accepted" (replaces the old automatic reset).
- Limits in `application.yml` (`app.files.max-size`, `app.files.max-per-document`), bound in `AppProperties`.
  Multipart limit set a little higher so an oversized file still gets a clear message; anything bigger gets 413.
- Sample data: one small valid PDF ("ClaimFlow sample document") for every document already provided.

**Front end**
- `DocumentList` (shared by claims and payouts): per document Provided / Missing, the files (download, size,
  uploader, date, Remove for the owner) and Upload file; payouts add the Decision column.
- `useDocumentFiles` hook: list, upload (quick check first), remove, download; refreshes the record afterwards.

**Documentation**
- New `docs/DESIGN.md`: architecture, request code flow (sequence + decision flowchart), packages, UML class and
  table diagrams, claim / payout / payout-document status flows, business process, upload rules, roles and the
  full access matrix, colour legend (badges, step bar, theme, charts), front-end structure, API table. All 14
  Mermaid diagrams were parsed and rendered with Mermaid 11 in headless Edge.
- README rewritten: what it does (with a process diagram), who can do what, colours, things to try, checks,
  layout, security (uploads included).

**Checks**
- Back end: 177 tests (was 159), Checkstyle clean. Front end: 57 tests (was 53), build and oxlint clean.
- Run-through through the proxy with the user's demo users: upload, renamed program refused, claims team 403,
  other agent 404, download as a PDF attachment, rework payout refused until the rejected document was replaced.
- Screenshots of both documents steps looked at. Found on the way: a blank page caused by Vite keeping a
  half-edited module; restarting the dev server fixed it (the code was right).

