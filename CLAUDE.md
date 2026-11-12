# ClaimFlow – project rules and status

Demo insurance-claims web app. It is a Java rebuild of the **Deceased Estates** Power Apps solution
(sibling repo `../sida4-deceased-estates`) with a different subject: Notification → **Claim**, Payment request →
**Payout**, DE team → **Claims team**, branch → **Agent**. Same process: step-by-step form, submit, team review
(accept / rework / cancel), payouts with per-file decisions, history, emails, reports.

Progress log: `docs/HISTORY.md`. Read it at the start of a session. Add a line there after every part.

## Next step

**All 5 parts are done.** Nothing is planned; ask the user what they want next. Ideas raised but not built: git
set-up (add `backend/bin/` to `.gitignore` first; ask before `git init`), agents cancelling their own claims,
tidying documents left over when a claim type changes, guarding against two people saving at once.

Design, diagrams and the access matrix: `docs/DESIGN.md` (keep it in step when behaviour changes; its Mermaid
diagrams were checked with the Mermaid 11 parser).

What exists:
- `ClaimService` / `PayoutService` / `FileService` hold every rule; `ClaimValidator` / `PayoutValidator` are the
  submit checks per step. `ClaimService.canSee` / `isOwner` / `EDITABLE` and the payout equivalents are public.
- Documents follow uploads: a document is provided while it has an active file (`claim_document` /
  `payout_document` are kept in step by `FileService`). The forms no longer carry documents.
- Payouts: a new file makes that document undecided; submit is refused while a document is "not accepted".
- Files: `document_file` (metadata, `active` flag) + `file_content` (bytes). Type from the first bytes (`FileKind`),
  limits in `application.yml` (`app.files.*`, bound in `AppProperties.Files`).
- `com.claimflow.common`: `Problem`, `BadRequestException` (400), `NotFoundException` (404),
  `InvalidStateException` (409), `IncompleteException` (422).
- Reports (`com.claimflow.report`): one `ReportTable` feeds the screen and the CSV; exports logged in
  `report_export`.
- Claims dashboard: `DashboardService` + `ReportQueries` / `DateRange`; front end `ClaimsDashboardView` and the
  HTML/CSS charts in `Charts.tsx` (no chart library). Chart colours are `--cf-chart-1/2` (validated pair).
- Front end: shared `StepBar`, `Field`, `DecisionPanel`, `StatusBadge`, `DocumentList`, `useDocumentFiles`; tested
  helpers in `claimForm.ts`, `payoutForm.ts`, `reports.ts`, `files.ts`, `format.ts`.

## Stack and layout

| Folder | What |
|---|---|
| `backend/` | Java 25, Spring Boot **4.1.2**, Gradle **9.8.2** wrapper (Kotlin DSL), H2 in memory, Spring Security 7, JPA, Lombok |
| `backend/src/main/resources/data.sql` | Sample data (16 claims, 6 payouts, a sample PDF per provided document, all statuses). Reloaded on every start |
| `backend/config/application.example.yml` | Template for the demo users |
| `backend/config/application.yml` | **Git-ignored** local file with the demo users' passwords |
| `frontend/` | React 19 + TypeScript (Vite 8, Vitest, oxlint). Dev server 5173, proxies `/api` and `/actuator` to 8080 |

Packages: `com.claimflow.{config, security, common, claim, payout, file, report, history, email, web}`.

## Run and check

- Back end: `cd backend && ./gradlew bootRun`
- Front end: `cd frontend && npm run dev`, then open http://localhost:5173
- Back end checks: `./gradlew clean check` (Checkstyle + tests). Always run `clean` first.
- Front end checks: `npm run build && npm test && npm run lint`
- Do not report a part as done with a failing build, test or lint. Review the code before reporting.

Demo users (local file; the user may change the passwords):

| User | Role |
|---|---|
| agent1 (Sam Lee) | AGENT |
| agent2 (Priya Shah) | AGENT |
| claims1 (Alex Morgan) | CLAIMS_TEAM |
| reader1 (Jordan Reed) | REPORT_READER |

## Rules (in addition to the user's global CLAUDE.md)

- **Security:**
  - Every rule is checked in the service layer; the front end only hides things.
  - Other people's drafts are never listed.
  - `AGENT` sees own claims only. `CLAIMS_TEAM` and `REPORT_READER` see all submitted claims. `REPORT_READER` changes nothing.
- **Errors:**
  - `GlobalExceptionHandler` returns generic `ErrorResponse(message)` only.
  - Add a handler for any new exception type, or it becomes a 500.
- **Queries:** Spring Data derived queries, named parameters or Criteria API specifications only.
- **Sign-in:**
  - Session sign-in via `POST /api/login` (form fields `username`, `password`); `POST /api/logout`.
  - Both return status codes only (204 / 401), never a redirect.
- **CSRF:**
  - Uses `csrf.spa()`.
  - The front end gets the `XSRF-TOKEN` cookie from `GET /api/csrf` and sends it back as `X-XSRF-TOKEN`.
- **Security headers:** CSP, nosniff, `X-Frame-Options: DENY` and `Referrer-Policy` are set in `SecurityConfig`. Keep them.
- **Look:**
  - Every colour, font and size is a CSS token in `frontend/src/theme.css`. No literal values in components.
  - Light, formal business style (changed at the user's request on 2026-11-12): white header and menu, soft grey
    page, navy primary (`--cf-primary`), thin muted-gold accent, tinted status badges, Open Sans. Not the dark FTD look.
- **Display:** dates as dd/mm/yyyy; times in Brisbane time (`Australia/Brisbane`); money in AUD.
- **Java code:**
  - `///` Javadoc on every class, method and field; `//` comments on enum values.
  - Records for DTOs.
  - JPA entities use `@Getter`/`@Setter`, not `@Data` (deliberate: equals/hashCode on entities).
- **Tests:**
  - JUnit assertions only (no AssertJ); `getFirst()`.
  - Mockito for services; `@SpringBootTest` + `@AutoConfigureMockMvc` for the API against the sample data.

## Gotchas found

- Spring Boot 4 moved test annotations: `org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc`.
- Do **not** use Spring Security's `csrf()` test helper.
  - It swaps the cookie CSRF store for a session store in the shared test context, which breaks other tests.
  - Use the real flow instead (see `SignInApiTest.withCsrf`).
- Tests run with `spring.config.location=optional:classpath:/,optional:classpath:/config/` (set in `build.gradle.kts`).
  - This stops the developer's local `config/application.yml` from overriding the test users.
- Checkstyle `HideUtilityClassConstructor` is off: Spring instantiates the `@SpringBootApplication` class.
- Jackson 3 fails on a missing JSON value for a primitive (`FAIL_ON_NULL_FOR_PRIMITIVES` is on). Use `Boolean`
  in request records for optional flags.
- `Set.of(...).contains(null)` throws a NullPointerException. Check for null first (drafts have empty fields).
- Charts: run the dataviz palette validator before changing chart colours (the brand teal fails chroma).
- Spring 7: `MockMultipartHttpServletRequestBuilder` no longer extends `MockHttpServletRequestBuilder`;
  `CsrfSupport.withCsrf` is generic over `AbstractMockHttpServletRequestBuilder`. Upload helper: `TestFiles`.
- Checkstyle does not read `///` comments: an import used only in a `@throws` tag is "unused". Use the fully
  qualified name in the tag instead.
- Vite's live reload can keep a half-edited module when a file is changed in two quick writes (seen as
  "X is not defined" in the browser while the build passes). Restart `npm run dev`.
- CSV exports: text cells starting with `= + - @`, tab or CR get a leading apostrophe (CSV injection). Keep it.
- Bash heredocs sometimes fail to parse here (quotes, backslashes). Write scripts to the scratchpad with the
  Write tool and run them instead.
- API tests that change data use `@Transactional` (rolled back) so the sample-data counts stay right.
  The CSRF helper for tests is `CsrfSupport`.
- oxlint flags `setState` called directly in `useEffect`.
  - Derive loading/error state from a keyed result instead (see `ClaimListPage`).

## Git

- No git repo yet. Ask the user before `git init` or any commit.
- Never push.
