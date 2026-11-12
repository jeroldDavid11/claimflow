import { useEffect, useState } from 'react'
import { ApiError, exportReport, getReportDefinitions, runReport } from '../api.ts'
import { ClaimsDashboardView } from '../components/ClaimsDashboardView.tsx'
import { formatMoney } from '../format.ts'
import { filterProblem, NO_FILTERS, saveFile } from '../reports.ts'
import type { ReportColumnKind, ReportDefinition, ReportFilters, ReportTable } from '../types.ts'

interface RunResult {
  key: string
  table: ReportTable | null
  error: string | null
}

interface Notice {
  kind: 'ok' | 'error'
  text: string
}

/** The message to show for a failed call. */
function messageOf(caught: unknown, fallback: string): string {
  return caught instanceof ApiError ? caught.message : fallback
}

/** How a cell shows: money as dollars, everything else as sent. */
function showCell(value: string, kind: ReportColumnKind): string {
  if (kind === 'MONEY') {
    return value === '' ? '-' : formatMoney(Number(value))
  }
  return value
}

/** The tab that shows the claims dashboard instead of a report. */
const DASHBOARD = 'dashboard'

/**
 * The Reports page (claims team and report readers): the claims dashboard, or pick a report, filter it, see the
 * rows, download a CSV. The back end checks the role again and logs every download.
 */
export function ReportsPage() {
  const [definitions, setDefinitions] = useState<ReportDefinition[] | null>(null)
  const [loadError, setLoadError] = useState<string | null>(null)
  const [code, setCode] = useState(DASHBOARD)
  const [filters, setFilters] = useState<ReportFilters>(NO_FILTERS)
  const [result, setResult] = useState<RunResult>({ key: '', table: null, error: null })
  const [notice, setNotice] = useState<Notice | null>(null)
  const [exporting, setExporting] = useState(false)

  const isDashboard = code === DASHBOARD
  const problem = filterProblem(filters)
  const key = `${code}|${JSON.stringify(filters)}`
  const loading = !isDashboard && problem === null && result.key !== key
  const table = loading || problem !== null ? null : result.table
  const error = problem ?? (loading ? null : result.error)

  useEffect(() => {
    let current = true
    getReportDefinitions()
      .then((list) => {
        if (current) {
          setDefinitions(list)
        }
      })
      .catch((caught: unknown) => {
        if (current) {
          setLoadError(messageOf(caught, 'The reports could not be loaded.'))
        }
      })
    return () => {
      current = false
    }
  }, [])

  useEffect(() => {
    if (code === DASHBOARD || filterProblem(filters) !== null) {
      return
    }
    let current = true
    const runKey = `${code}|${JSON.stringify(filters)}`
    runReport(code, filters)
      .then((rows) => {
        if (current) {
          setResult({ key: runKey, table: rows, error: null })
        }
      })
      .catch((caught: unknown) => {
        if (current) {
          setResult({ key: runKey, table: null, error: messageOf(caught, 'The report could not be run.') })
        }
      })
    return () => {
      current = false
    }
  }, [code, filters])

  if (loadError) {
    return (
      <section className="card">
        <h1>Reports</h1>
        <div className="error" role="alert">
          {loadError}
        </div>
      </section>
    )
  }
  if (!definitions) {
    return <p className="muted">Loading…</p>
  }

  const definition = definitions.find((d) => d.code === code) ?? definitions[0]
  const tabs = [{ code: DASHBOARD, label: 'Dashboard' }, ...definitions]

  function chooseReport(next: string) {
    setCode(next)
    // Each report has its own status and type choices, so those filters start again; the dates stay
    setFilters((previous) => ({ ...previous, status: '', type: '' }))
    setNotice(null)
  }

  function change(patch: Partial<ReportFilters>) {
    setFilters((previous) => ({ ...previous, ...patch }))
    setNotice(null)
  }

  async function handleExport() {
    setExporting(true)
    setNotice(null)
    try {
      const { file, fileName } = await exportReport(code, filters)
      saveFile(file, fileName)
      setNotice({ kind: 'ok', text: `Downloaded ${fileName}.` })
    } catch (caught) {
      setNotice({ kind: 'error', text: messageOf(caught, 'The report could not be downloaded.') })
    } finally {
      setExporting(false)
    }
  }

  return (
    <section className="card">
      <h1>Reports</h1>

      <div className="tabs" role="tablist">
        {tabs.map((d) => (
          <button
            key={d.code}
            type="button"
            role="tab"
            aria-selected={d.code === code}
            onClick={() => chooseReport(d.code)}
          >
            {d.label}
          </button>
        ))}
      </div>

      {isDashboard ? (
        <ClaimsDashboardView />
      ) : (
        <>
      <p className="muted">{definition.description}</p>

      <div className="toolbar">
        <label className="field field-inline">
          <span>From</span>
          <input type="date" value={filters.from} onChange={(e) => change({ from: e.target.value })} />
        </label>
        <label className="field field-inline">
          <span>To</span>
          <input type="date" value={filters.to} onChange={(e) => change({ to: e.target.value })} />
        </label>
        {definition.statuses.length > 0 && (
          <select aria-label="Filter by status" value={filters.status} onChange={(e) => change({ status: e.target.value })}>
            <option value="">All statuses</option>
            {definition.statuses.map((option) => (
              <option key={option.code} value={option.code}>
                {option.label}
              </option>
            ))}
          </select>
        )}
        {definition.types.length > 0 && (
          <select aria-label="Filter by type" value={filters.type} onChange={(e) => change({ type: e.target.value })}>
            <option value="">All types</option>
            {definition.types.map((option) => (
              <option key={option.code} value={option.code}>
                {option.label}
              </option>
            ))}
          </select>
        )}
        <button type="button" className="btn btn-light" onClick={() => change(NO_FILTERS)}>
          Clear filters
        </button>
        <span className="spacer" />
        <span className="muted">{loading ? 'Loading…' : table ? `${table.rows.length} rows` : ''}</span>
        <button type="button" className="btn" disabled={exporting || table === null} onClick={handleExport}>
          {exporting ? 'Downloading…' : 'Download CSV'}
        </button>
      </div>

      {notice && (
        <div className={notice.kind === 'ok' ? 'notice' : 'error'} role={notice.kind === 'ok' ? 'status' : 'alert'}>
          {notice.text}
        </div>
      )}
      {error && (
        <div className="error" role="alert">
          {error}
        </div>
      )}

      {table && table.rows.length === 0 && <p className="muted">Nothing matches these filters.</p>}

      {table && table.rows.length > 0 && (
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                {table.columns.map((column) => (
                  <th key={column.label} className={column.kind === 'TEXT' ? undefined : 'amount'}>
                    {column.label}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {table.rows.map((row, rowIndex) => (
                // Report rows have no ID; the table is replaced whole on every run
                <tr key={rowIndex}>
                  {row.map((cell, cellIndex) => {
                    const column = table.columns[cellIndex]
                    return (
                      <td
                        key={column.label}
                        className={column.kind === 'TEXT' ? (cell.length > 40 ? 'wrap' : undefined) : 'amount'}
                      >
                        {showCell(cell, column.kind)}
                      </td>
                    )
                  })}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
        </>
      )}
    </section>
  )
}
