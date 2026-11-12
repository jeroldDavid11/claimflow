# ClaimFlow – design

How ClaimFlow is built: the architecture, how a request flows through the code, the data model (UML), the status
flows, who can do what, and what the colours mean.

The diagrams are [Mermaid](https://mermaid.js.org/). GitHub and VS Code (with a Mermaid preview extension) show them
as pictures.

**Contents**

1. [Architecture](#1-architecture)
2. [Code flow of a request](#2-code-flow-of-a-request)
3. [Packages and layers](#3-packages-and-layers)
4. [Data model (UML)](#4-data-model-uml)
5. [Status flows](#5-status-flows)
6. [Business process](#6-business-process)
7. [Upload rules](#7-upload-rules)
8. [Roles, responsibilities and access](#8-roles-responsibilities-and-access)
9. [Colours and labels](#9-colours-and-labels)
10. [Front-end structure](#10-front-end-structure)
11. [API](#11-api)

---

## 1. Architecture

```mermaid
flowchart LR
    user([User in a browser])
    subgraph fe["Front end – React 19 + TypeScript (Vite, port 5173)"]
        pages["Pages<br/>Claims · Payouts · Reports"]
        api["api.ts<br/>fetch + CSRF header"]
    end
    subgraph be["Back end – Spring Boot 4.1 (port 8080)"]
        sec["Spring Security<br/>session sign-in · CSRF · roles · security headers"]
        ctl["Controllers<br/>(REST, /api/...)"]
        svc["Services<br/>every business and access rule"]
        repo["Repositories<br/>(Spring Data JPA)"]
        mail["EmailService<br/>(writes to the log)"]
        err["GlobalExceptionHandler<br/>generic error messages"]
    end
    db[("H2 in memory<br/>sample data loaded at start")]

    user --> pages --> api
    api -- "/api/* (Vite proxy in development)" --> sec --> ctl --> svc --> repo --> db
    svc --> mail
    ctl -. "errors" .-> err
```

- **The back end is the only place rules live.** The front end hides buttons a user cannot use, but every request
  is checked again in the service layer.
- **One site, no CORS:** in development the browser talks only to Vite, which passes `/api` to Spring Boot, so the
  session and CSRF cookies stay on one origin.
- **No mail server:** "emails" are log lines (recipient + subject only). The claimant is never emailed.

## 2. Code flow of a request

Example: an agent submits a claim. Every change follows the same path.

```mermaid
sequenceDiagram
    autonumber
    actor Agent
    participant UI as ClaimPage (React)
    participant API as api.ts
    participant SEC as Spring Security
    participant C as ClaimController
    participant S as ClaimService
    participant V as ClaimValidator
    participant R as Repositories
    participant M as EmailService
    participant H as GlobalExceptionHandler

    Agent->>UI: clicks Submit on step 5
    UI->>API: saveClaim(form), then submitClaim(id)
    API->>SEC: POST /api/claims/{id}/submit + session cookie + X-XSRF-TOKEN
    SEC->>SEC: signed in? CSRF token matches?
    SEC->>C: request with the signed-in user
    C->>S: submit(currentUser, id)
    S->>R: load the claim
    S->>S: may this user see it? owns it? Draft or Rework?
    S->>V: check every step
    alt something is missing
        V-->>S: problems (step, field, message)
        S-->>H: IncompleteException
        H-->>UI: 422 + problems
        UI-->>Agent: red markers on the step bar, messages on the fields
    else complete
        S->>R: status = Under review, write history row
        S->>M: email the claims team (logged)
        S-->>C: ClaimDetail
        C-->>UI: 200 + claim
        UI-->>Agent: "Submitted. The claims team has been told."
    end
```

**What every request goes through:**

```mermaid
flowchart TD
    A[Request] --> B{Signed in?}
    B -- no --> B1[401]
    B -- yes --> C{Change? POST / PUT / DELETE}
    C -- yes --> D{CSRF token matches?}
    D -- no --> D1[403]
    D -- yes --> E
    C -- no --> E[Controller: validate input<br/>@Valid, @Pattern, @Positive]
    E -- bad input --> E1[400 'The request is not valid.']
    E --> F[Service: load record]
    F --> G{User may see it?}
    G -- no --> G1[404 'Not found.'<br/>same answer as 'does not exist']
    G -- yes --> H{User's role / ownership allows this?}
    H -- no --> H1[403 'You do not have access to this.']
    H -- yes --> I{Status allows this?}
    I -- no --> I1[409 'This cannot be changed in its current status.']
    I -- yes --> J{Complete enough?}
    J -- no --> J1[422 + problems to fix]
    J -- yes --> K[Change it, write history, log email] --> L[200 / 201 / 204]
```

## 3. Packages and layers

```mermaid
flowchart TB
    subgraph web["web"]
        GEH[GlobalExceptionHandler]
        ER[ErrorResponse / ValidationErrorResponse]
    end
    subgraph features["Feature packages (controller → service → repository)"]
        claim["claim<br/>Claim, ClaimService, ClaimValidator"]
        payout["payout<br/>Payout, PayoutService, PayoutValidator"]
        file["file<br/>DocumentFile, FileService, FileKind"]
        report["report<br/>ReportService, DashboardService, CsvWriter"]
    end
    subgraph shared["Shared"]
        common["common<br/>Problem + 400/404/409/422 exceptions"]
        history["history<br/>ActionHistory"]
        email["email<br/>EmailService"]
        security["security<br/>CurrentUser, Role"]
        config["config<br/>SecurityConfig, AppProperties, Clock"]
    end
    payout --> claim
    file --> claim
    file --> payout
    report --> claim
    report --> payout
    features --> common
    features --> history
    claim --> email
    payout --> email
    features --> security
```

| Package | Holds |
|---|---|
| `config` | Security (session sign-in, CSRF, headers), demo users and upload limits (`AppProperties`), the Brisbane clock |
| `security` | `CurrentUser` (sign-in name + role), `Role` |
| `common` | `Problem`, `BadRequestException` (400), `NotFoundException` (404), `InvalidStateException` (409), `IncompleteException` (422) |
| `claim` | Claims: entity, form, validator, service, controller |
| `payout` | Payouts: entity, documents with decisions, validator, service, controller |
| `file` | Uploaded files: content check, owner-only rules, download |
| `report` | Reports, CSV export, export log, claims dashboard |
| `history` | The action history (one row per change) |
| `email` | Workflow emails (logged) |
| `web` | Turning exceptions into generic error responses |

## 4. Data model (UML)

### Classes

```mermaid
classDiagram
    direction LR
    class Claim {
        Long id
        String refNo
        ClaimStatus status
        ClaimType claimType
        String policyNumber
        String claimantName
        String claimantEmail
        String claimantPhone
        LocalDate incidentDate
        String description
        BigDecimal amountClaimed
        String policeReportNumber
        boolean declarationAccurate
        boolean declarationConsent
        String createdBy
        Instant createdOn
        Instant modifiedOn
        Instant submittedOn
    }
    class ThirdParty {
        <<embeddable record>>
        String name
        ThirdPartyRole role
        String phone
        String details
    }
    class Payout {
        Long id
        String refNo
        Long claimId
        PayoutStatus status
        PayoutType payoutType
        String payeeName
        String reference
        BigDecimal amount
        LocalDate dueDate
        String bsb
        String accountNumber
        boolean declarationPayeeChecked
        int reworkCount
        String createdBy
        Instant submittedOn
    }
    class PayoutDocument {
        <<embeddable record>>
        PayoutDocType documentType
        DocumentDecision decision
        String decidedBy
        Instant decidedOn
    }
    class DocumentFile {
        Long id
        Long claimId
        Long payoutId
        String documentType
        String fileName
        String contentType
        long sizeBytes
        String sha256
        Long contentId
        boolean active
        String uploadedBy
        Instant uploadedOn
        String removedBy
    }
    class FileContent {
        Long id
        bytes content
    }
    class ActionHistory {
        Long id
        Long claimId
        Long payoutId
        HistoryAction action
        String comments
        String actionedBy
        Instant actionedOn
    }
    class ReportExport {
        Long id
        ReportType report
        String filters
        int rowCount
        String exportedBy
        Instant exportedOn
    }

    Claim "1" *-- "0..20" ThirdParty : thirdParties
    Claim "1" --> "0..*" RequiredDocument : documentsProvided
    Claim "1" <-- "0..*" Payout : claimId
    Payout "1" *-- "0..*" PayoutDocument : documents
    Claim "1" <-- "0..*" DocumentFile : claimId
    Payout "0..1" <-- "0..*" DocumentFile : payoutId
    DocumentFile "1" --> "1" FileContent : contentId
    Claim "1" <-- "0..*" ActionHistory : claimId
    Payout "0..1" <-- "0..*" ActionHistory : payoutId
```

`REPORT_EXPORT` stands alone: it is the log of CSV downloads.

Links between tables are plain ID columns (`claimId`, `payoutId`), not JPA relationships, so each service loads
exactly what it needs.

### Enums

```mermaid
classDiagram
    direction LR
    class ClaimStatus {
        <<enum>>
        DRAFT
        UNDER_REVIEW
        REWORK
        COMPLETED
        CANCELLED
        DRAFT_DELETED
    }
    class PayoutStatus {
        <<enum>>
        DRAFT
        UNDER_REVIEW
        REWORK
        ACCEPTED
        CANCELLED
        DRAFT_DELETED
    }
    class ClaimType {
        <<enum>>
        MOTOR
        HOME
        CONTENTS
        TRAVEL
        HEALTH
    }
    class PayoutType {
        <<enum>>
        REPAIRER
        REIMBURSE_CLAIMANT
        SETTLEMENT
    }
    class Role {
        <<enum>>
        AGENT
        CLAIMS_TEAM
        REPORT_READER
    }
    class DocumentDecision {
        <<enum>>
        ACCEPTED
        NOT_ACCEPTED
    }
```

**Documents needed:**

| Claim type | Documents |
|---|---|
| Motor | Signed claim form, Police report, Photos of the damage, Repair quote |
| Home | Signed claim form, Photos of the damage, Repair quote |
| Contents | Signed claim form, Police report, Photos of the damage, Proof of ownership or receipts |
| Travel | Signed claim form, Proof of ownership or receipts, Travel booking and itinerary, Itemised medical invoice |
| Health | Signed claim form, Itemised medical invoice |

| Payout type | Documents |
|---|---|
| Pay a repairer or supplier | Invoice or quote, Payee bank details |
| Reimburse the claimant | Invoice or quote, Proof of payment (receipt), Payee bank details |
| Cash settlement | Signed settlement acceptance, Payee bank details |

### Tables

```mermaid
erDiagram
    CLAIM ||--o{ CLAIM_THIRD_PARTY : has
    CLAIM ||--o{ CLAIM_DOCUMENT : "documents provided"
    CLAIM ||--o{ PAYOUT : "paid out by"
    PAYOUT ||--o{ PAYOUT_DOCUMENT : "documents and decisions"
    CLAIM ||--o{ DOCUMENT_FILE : files
    PAYOUT |o--o{ DOCUMENT_FILE : files
    DOCUMENT_FILE ||--|| FILE_CONTENT : bytes
    CLAIM ||--o{ ACTION_HISTORY : history
    PAYOUT |o--o{ ACTION_HISTORY : history

    CLAIM {
        bigint id PK
        varchar ref_no UK
        varchar status
        varchar claim_type
        decimal amount_claimed
        varchar created_by
    }
    PAYOUT {
        bigint id PK
        varchar ref_no UK
        bigint claim_id FK
        varchar status
        decimal amount
        int rework_count
    }
    DOCUMENT_FILE {
        bigint id PK
        bigint claim_id FK
        bigint payout_id FK
        varchar document_type
        varchar file_name
        boolean active
    }
    FILE_CONTENT {
        bigint id PK
        blob content
    }
    ACTION_HISTORY {
        bigint id PK
        bigint claim_id FK
        bigint payout_id FK
        varchar action
        varchar comments
    }
    REPORT_EXPORT {
        bigint id PK
        varchar report
        varchar filters
        int row_count
        varchar exported_by
    }
```

## 5. Status flows

### Claim

```mermaid
stateDiagram-v2
    [*] --> Draft : agent creates (gets CF-number)
    Draft --> Draft : agent saves / uploads
    Draft --> DraftDeleted : agent deletes
    Draft --> UnderReview : agent submits (every step complete)
    UnderReview --> Completed : claims team accepts
    UnderReview --> Rework : claims team sends back (comment required)
    UnderReview --> Cancelled : claims team cancels (comment required)
    Rework --> Rework : agent fixes / uploads
    Rework --> UnderReview : agent resubmits
    Completed --> [*] : payouts can now be requested
    Cancelled --> [*]
    DraftDeleted --> [*]

    state "Draft deleted" as DraftDeleted
    state "Under review" as UnderReview
```

### Payout

```mermaid
stateDiagram-v2
    [*] --> Draft : claim owner requests (claim must be Completed)
    Draft --> DraftDeleted : agent deletes
    Draft --> UnderReview : agent submits (complete, amount within what is left)
    UnderReview --> Accepted : claims team accepts (every document accepted)
    UnderReview --> Rework : sent back (comment, rework count + 1)
    UnderReview --> Cancelled : cancelled (comment)
    Rework --> UnderReview : agent resubmits (no document still 'not accepted')
    Accepted --> [*]
    Cancelled --> [*]
    DraftDeleted --> [*]

    state "Draft deleted" as DraftDeleted
    state "Under review" as UnderReview
```

### A payout document

```mermaid
stateDiagram-v2
    [*] --> Missing
    Missing --> NotDecided : owner uploads a file
    NotDecided --> Accepted : claims team accepts
    NotDecided --> NotAccepted : claims team rejects
    Accepted --> NotAccepted : claims team changes its mind
    NotAccepted --> Accepted : claims team changes its mind
    NotAccepted --> NotDecided : owner uploads a new file
    Accepted --> NotDecided : owner uploads another file
    NotDecided --> Missing : owner removes the last file

    state "Not decided" as NotDecided
    state "Not accepted" as NotAccepted
```

## 6. Business process

```mermaid
flowchart TD
    subgraph agent["Agent"]
        a1[New claim: fill steps 1-3, 5] --> a2[Upload documents on step 4]
        a2 --> a3[Submit]
        a5[Fix and resubmit]
        a6[Request payout on the completed claim]
        a7[Upload payout documents and submit]
        a9[Replace rejected documents and resubmit]
    end
    subgraph team["Claims team"]
        t1{Decide on the claim}
        t2{Decide on each payout document,<br/>then on the payout}
    end
    subgraph reader["Report reader"]
        r1[Dashboard, reports, CSV]
    end
    a3 --> t1
    t1 -- Rework + comment --> a5 --> t1
    t1 -- Cancel + comment --> x1([Claim cancelled])
    t1 -- Accept --> c1([Claim completed]) --> a6 --> a7 --> t2
    t2 -- Rework + comment --> a9 --> t2
    t2 -- Cancel + comment --> x2([Payout cancelled])
    t2 -- Accept --> p1([Payout accepted])
    c1 -.-> r1
    p1 -.-> r1
```

Each arrow into the claims team logs an email to `claims-team`; each decision logs an email to the agent.

## 7. Upload rules

```mermaid
flowchart TD
    U[Upload a file for a document] --> A{Can the user see the claim / payout?}
    A -- no --> A1[404]
    A -- yes --> B{Is the user its owner - the agent who lodged it?}
    B -- no --> B1[403: claims team and report readers only download]
    B -- yes --> C{Is it Draft or Rework?}
    C -- no --> C1[409: files are locked under review and after]
    C -- yes --> D{Does its type need this document?}
    D -- no --> D1[422 'not needed for a ... claim']
    D -- yes --> E{Fewer than 5 files on this document?}
    E -- no --> E1[422 'at most 5 files']
    E -- yes --> F{Content check}
    F -- "empty / over 10 MB / not PDF-JPG-PNG by its first bytes / name ending does not match" --> F1[422 with the reason]
    F -- ok --> G[Store bytes + metadata, clean the file name,<br/>mark the document provided,<br/>payout: decision back to 'not decided',<br/>history row 'File uploaded']
```

- **Downloads:** anyone who can see the claim or payout. Always sent as an attachment, never opened in the page,
  with `X-Content-Type-Options: nosniff`. Every download writes a history row.
- **Removing:** the owner, while Draft or Rework. The file is kept, marked inactive (audit trail). When a
  document's last file is removed, the document is missing again.

## 8. Roles, responsibilities and access

| Role | Demo user | Responsible for |
|---|---|---|
| **Agent** | `agent1` (Sam Lee), `agent2` (Priya Shah) | Lodging claims for their claimants, uploading the documents, fixing claims sent back, requesting payouts on their completed claims |
| **Claims team** | `claims1` (Alex Morgan) | Reviewing submitted claims and payouts, deciding on each payout document, accepting / sending back / cancelling, watching the dashboard |
| **Report reader** | `reader1` (Jordan Reed) | Looking at claims, payouts, the dashboard and reports; exporting CSV. Changes nothing |

**What each role can do** (✅ yes · ❌ no · 🔸 own records only):

| Action | Agent | Claims team | Report reader |
|---|:-:|:-:|:-:|
| See the claims list | 🔸 own claims | ✅ all submitted | ✅ all submitted |
| See drafts | 🔸 own | ❌ | ❌ |
| Create a claim | ✅ | ❌ | ❌ |
| Edit / save / submit a claim (Draft or Rework) | 🔸 | ❌ | ❌ |
| Delete a draft claim | 🔸 | ❌ | ❌ |
| Accept / send back / cancel a claim (Under review) | ❌ | ✅ | ❌ |
| Request a payout (claim Completed) | 🔸 | ❌ | ❌ |
| Edit / submit / delete a payout | 🔸 | ❌ | ❌ |
| Accept or reject a payout document | ❌ | ✅ | ❌ |
| Accept / send back / cancel a payout | ❌ | ✅ | ❌ |
| Upload or remove files (Draft or Rework) | 🔸 | ❌ | ❌ |
| Download files | 🔸 | ✅ | ✅ |
| Dashboard and reports | ❌ | ✅ | ✅ |
| Export reports to CSV | ❌ | ✅ | ✅ |

Asking for a record you may not see gives the same `404 Not found` as a record that does not exist, so nobody can
probe for other people's claims.

## 9. Colours and labels

All colours are tokens in `frontend/src/theme.css`; components never use literal colours.

### Status badges

```mermaid
flowchart LR
    d[Draft]:::draft
    r[Under review]:::review
    w[Rework]:::rework
    c[Completed / Accepted]:::done
    x[Cancelled / Draft deleted]:::cancelled
    classDef draft fill:#f1f2f4,stroke:#6b7280,color:#6b7280
    classDef review fill:#e7f1fb,stroke:#1f5fa8,color:#1f5fa8
    classDef rework fill:#fdf3e7,stroke:#b45309,color:#b45309
    classDef done fill:#e8f5ec,stroke:#15803d,color:#15803d
    classDef cancelled fill:#fdecea,stroke:#b42318,color:#b42318
```

| Badge | Text / outline | Fill | Means |
|---|---|---|---|
| ⚪ Draft | `#6b7280` grey | `#f1f2f4` | Being filled in; only its agent sees it |
| 🔵 Under review | `#1f5fa8` blue | `#e7f1fb` | Waiting for the claims team |
| 🟠 Rework | `#b45309` amber | `#fdf3e7` | Sent back to the agent to fix |
| 🟢 Completed / Accepted | `#15803d` green | `#e8f5ec` | Done: claim accepted, or payout accepted for payment |
| 🔴 Cancelled / Draft deleted | `#b42318` red | `#fdecea` | Stopped |

### Step bar and documents

| Marker | Means |
|---|---|
| 🟢 green circle with ✓ | Step complete (nothing missing on the saved record) |
| 🔴 red circle with ! | Step has a problem to fix (after Submit or a refused save) |
| 🔵 navy pill | The step you are on |
| grey number | Not complete yet |
| 🟢 "✓ Provided" | The document has at least one file |
| ⚪ "Missing" | No file yet |
| green "Accepted" / red "Not accepted" | The claims team's decision on a payout document |

### Theme and charts

| Token | Colour | Used for |
|---|---|---|
| `--cf-primary` | `#1f3a5f` navy | Buttons, headings, current step, selected tab, top line of the header |
| `--cf-accent` | `#b08d3c` muted gold | The decision box's side line |
| `--cf-page` | `#f5f7fa` | Page background (cards are white) |
| `--cf-error` | `#b42318` | Error messages, red markers, Remove links |
| `--cf-success` | `#15803d` | "Saved" messages, ticks |
| `--cf-chart-1` | `#2a78d6` blue | Charts: single series, and "Claimed" |
| `--cf-chart-2` | `#eb6834` orange | Charts: "Paid out" |

The chart pair was checked with a colour-blind palette validator (the brand teal failed its chroma check). Every
chart also has a "Show as table" view, so no value depends on colour.

## 10. Front-end structure

```mermaid
flowchart TD
    App --> LoginPage
    App --> Shell["Header · NavMenu · Footer"]
    Shell --> ClaimListPage
    Shell --> ClaimPage
    Shell --> PayoutListPage
    Shell --> PayoutPage
    Shell --> ReportsPage
    ClaimPage --> StepBar
    ClaimPage --> ClaimSteps["ClaimSteps<br/>Claimant · Incident · Third parties · Documents · Checklist"]
    ClaimPage --> ClaimPayouts
    ClaimPage --> DecisionPanel
    PayoutPage --> StepBar
    PayoutPage --> PayoutSteps["PayoutSteps<br/>Payout and payee · Documents · Checklist"]
    PayoutPage --> DecisionPanel
    ClaimSteps --> DocumentList
    PayoutSteps --> DocumentList
    ReportsPage --> ClaimsDashboardView --> Charts["Charts<br/>StatTile · BarList · ColumnChart · PairedBarList"]
    ClaimPage -.-> useDocumentFiles
    PayoutPage -.-> useDocumentFiles
    useDocumentFiles -.-> api["api.ts"]
```

| File | Holds |
|---|---|
| `api.ts` | Every call to the back end; adds the CSRF header to changes |
| `claimForm.ts`, `payoutForm.ts` | Form state ↔ request, format checks, step states (tested) |
| `reports.ts`, `files.ts`, `format.ts` | Report filters, file checks, dates / money / search (tested) |
| `useDocumentFiles.ts` | Load, upload, remove and download files for a claim or payout |
| `theme.css` | Every colour, font and size |

## 11. API

All under `/api`, signed-in users only (except sign-in and the CSRF cookie). Changes need the `X-XSRF-TOKEN` header.

| Method | Path | Who | Does |
|---|---|---|---|
| POST | `/login`, `/logout` | anyone | Sign in (form fields) / out; 204 or 401 |
| GET | `/me`, `/csrf` | signed in / anyone | Current user / sets the `XSRF-TOKEN` cookie |
| GET | `/claims?scope=mine\|all&status=` | all roles | Claims list |
| GET | `/claims/form-options` | all roles | Claim types, roles, documents |
| GET | `/claims/{id}` | who may see it | One claim with rights, problems, history |
| POST / PUT | `/claims`, `/claims/{id}` | agent (owner) | Create / save a claim |
| POST | `/claims/{id}/submit` | agent (owner) | Submit (422 with problems when incomplete) |
| POST | `/claims/{id}/decision` | claims team | Accept / rework / cancel |
| DELETE | `/claims/{id}` | agent (owner) | Delete a draft |
| GET / POST | `/claims/{id}/payouts` | see / owner | A claim's payouts / request one |
| GET | `/payouts?scope=&status=`, `/payouts/form-options` | all roles | Payouts list, payout choices |
| GET / PUT / DELETE | `/payouts/{id}` | see / owner | One payout / save / delete a draft |
| POST | `/payouts/{id}/submit` | agent (owner) | Submit a payout |
| POST | `/payouts/{id}/documents/{type}/decision` | claims team | Accept / reject one document |
| POST | `/payouts/{id}/decision` | claims team | Accept / rework / cancel a payout |
| GET / POST | `/claims/{id}/files`, `/payouts/{id}/files` | see / owner | List files / upload (multipart: `documentType`, `file`) |
| GET / DELETE | `/files/{id}` | see / owner | Download / remove a file |
| GET | `/reports`, `/reports/dashboard`, `/reports/{code}` | claims team, report reader | Report list, dashboard, one report |
| POST | `/reports/{code}/export` | claims team, report reader | CSV download (logged) |

Errors are always a short generic body: `{"message": "..."}`, plus `problems` for 422.
