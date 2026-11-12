# ClaimFlow

A demo insurance-claims web app. Agents lodge claims and upload the documents; the claims team reviews them
(accept, send back for rework, cancel) and approves payouts document by document; report readers follow everything
on a dashboard and in reports. It follows the same process as the Deceased Estates Power Apps solution, rebuilt as a
Java web app with a different subject.

**Design, diagrams and access rules:** [docs/DESIGN.md](docs/DESIGN.md) (architecture, code flow, UML, status
flows, upload rules, who can do what, colours, API). **Build log:** [docs/HISTORY.md](docs/HISTORY.md).

| Part | Technology |
|---|---|
| Back end | Java 25, Spring Boot 4.1, Spring Security 7, Spring Data JPA, Lombok |
| Database | H2 in memory. The sample data (16 claims, 6 payouts, sample PDFs) in `backend/src/main/resources/data.sql` is loaded at every start |
| Front end | React 19 + TypeScript, built with Vite; charts in plain HTML/CSS (no chart library) |

## What it does

| Part | What | Status |
|---|---|---|
| 1 | Set-up, sign-in and roles, sample data, claims list | Done |
| 2 | Claim form in 6 steps, save and submit, claims team decision, history, emails (logged) | Done |
| 3 | Payouts on completed claims, a decision per document, accept / rework / cancel | Done |
| 4 | Reports, claims dashboard and CSV export | Done |
| 5 | Document uploads with owner-only rules | Done |

```mermaid
flowchart LR
    A[Agent lodges a claim<br/>and uploads documents] --> B{Claims team<br/>reviews}
    B -- rework --> A
    B -- cancel --> X([Cancelled])
    B -- accept --> C([Completed])
    C --> D[Agent requests a payout<br/>and uploads its documents]
    D --> E{Claims team decides each<br/>document, then the payout}
    E -- rework --> D
    E -- accept --> F([Payout accepted])
    C -.-> R[Dashboard and reports]
    F -.-> R
```

- **Claims** (`CF-000001`): claimant and policy, incident, third parties, documents, agent checklist, then decision
  and history. The step bar ticks complete steps and marks problems in red after Submit.
- **Payouts** (`PO-000001`): only on a completed claim, by its agent, for no more than what is left of the amount
  claimed. The claims team accepts or rejects each document before deciding on the payout.
- **Documents:** PDF, JPG or PNG, up to 10 MB, up to 5 files per document. A document counts as provided once it
  has a file.
- **Reports:** a claims dashboard (7 figures, 4 charts), claim details, payout details, rework requests and a status
  summary, each downloadable as CSV.
- **History:** every change, decision, upload and download is recorded and shown on the record.
- **Emails:** written to the back-end log (no mail server); the claimant is never emailed.

## Who can do what

| Role | Demo user | Responsible for |
|---|---|---|
| Agent | `agent1` (Sam Lee), `agent2` (Priya Shah) | Lodging claims, uploading documents, fixing claims sent back, requesting payouts |
| Claims team | `claims1` (Alex Morgan) | Deciding on claims, payout documents and payouts; watching the dashboard |
| Report reader | `reader1` (Jordan Reed) | Viewing everything, reports and CSV exports; changes nothing |

| Action | Agent | Claims team | Report reader |
|---|:-:|:-:|:-:|
| See claims and payouts | own only | all submitted | all submitted |
| Create, edit, submit, delete drafts | own | ❌ | ❌ |
| Upload / remove files (Draft or Rework) | own | ❌ | ❌ |
| Download files | own | ✅ | ✅ |
| Accept / send back / cancel | ❌ | ✅ | ❌ |
| Decide on payout documents | ❌ | ✅ | ❌ |
| Dashboard, reports, CSV | ❌ | ✅ | ✅ |

Drafts are only ever shown to the agent who owns them. The full table is in
[docs/DESIGN.md § 8](docs/DESIGN.md#8-roles-responsibilities-and-access).

## Colours

| Badge | Colour | Means |
|---|---|---|
| ⚪ Draft | grey | Being filled in; only its agent sees it |
| 🔵 Under review | blue | Waiting for the claims team |
| 🟠 Rework | amber | Sent back to the agent to fix |
| 🟢 Completed / Accepted | green | Claim accepted, or payout accepted for payment |
| 🔴 Cancelled | red | Stopped |

Step bar: 🟢 ✓ step complete · 🔴 ! problem to fix · navy = the step you are on. Exact colour values and the chart
colours are in [docs/DESIGN.md § 9](docs/DESIGN.md#9-colours-and-labels).

## Run it

1. **Demo users (once):** copy `backend/config/application.example.yml` to `backend/config/application.yml` and
   set a password for each user. That file is git-ignored, so passwords never go into the repo.
2. **Back end** (port 8080):

   ```
   cd backend
   ./gradlew bootRun
   ```

3. **Front end** (port 5173; it passes `/api` calls to the back end):

   ```
   cd frontend
   npm install
   npm run dev
   ```

4. Open <http://localhost:5173> and sign in. Every restart of the back end puts the sample data back.

**Things to try:**

| Sign in as | Try |
|---|---|
| `agent1` | Open **CF-000006** (Rework): read the comment on step 6, upload the missing photos on step 4, resubmit |
| `agent1` | Open **CF-000014** (Completed) → step 6 → **+ Request payout** |
| `agent2` | Open payout **PO-000003** (Rework): replace the rejected bank details, resubmit |
| `claims1` | Open payout **PO-000002**: accept or reject each document on step 2, then decide on step 4 |
| `claims1` / `reader1` | **Reports → Dashboard**, change the dates, download a CSV |

## Check it

```
cd backend && ./gradlew clean check     # Checkstyle + 177 tests
cd frontend && npm run build && npm test && npm run lint     # 57 tests
```

## Project layout

| Folder | What |
|---|---|
| `backend/src/main/java/com/claimflow/` | `config`, `security`, `common`, `claim`, `payout`, `file`, `report`, `history`, `email`, `web` |
| `backend/src/main/resources/` | `application.yml` (shared settings, upload limits), `data.sql` (sample data) |
| `backend/config/` | `application.example.yml` (template); your local `application.yml` with passwords (git-ignored) |
| `frontend/src/` | `pages/`, `components/`, `api.ts`, form and report helpers, `theme.css` |
| `docs/` | `DESIGN.md` (design and diagrams), `HISTORY.md` (build log) |

## Security

- Every rule is checked by the back end; the front end only hides what a user cannot use.
- Session sign-in with CSRF protection: the front end reads the `XSRF-TOKEN` cookie (from `/api/csrf`) and sends
  it back as the `X-XSRF-TOKEN` header on every change, uploads included.
- Passwords are BCrypt-encoded at start-up and never logged.
- Headers on every response: Content-Security-Policy, `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`,
  `Referrer-Policy: strict-origin-when-cross-origin`.
- Errors return short, generic messages; details are logged on the server only. A record you may not see answers
  `404`, the same as one that does not exist.
- **Uploads:** the file type is worked out from the file's first bytes (a renamed program is refused), the size is
  limited, file names are cleaned, and downloads are always sent as attachments. Only the owner may upload or
  remove, and only while the claim or payout is Draft or Rework. Removed files are kept, marked inactive.
- Reports are for the claims team and report readers only. Every CSV export is logged, and text cells are guarded
  against spreadsheet formulas (CSV injection).
- Logs hold reference numbers and sign-in names only: no claimant names, emails, bank details or passwords.
- Only `/actuator/health` and `/actuator/info` are public.
