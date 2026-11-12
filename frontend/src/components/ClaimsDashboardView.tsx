import { useEffect, useState } from 'react'
import { ApiError, getClaimsDashboard } from '../api.ts'
import { formatCompactMoney, formatMoney, formatPercent, todayInBrisbane } from '../format.ts'
import { DATE_PRESETS, filterProblem, NO_FILTERS, presetRange } from '../reports.ts'
import type { DatePreset } from '../reports.ts'
import type { ClaimsDashboard } from '../types.ts'
import { BarList, ChartCard, ColumnChart, PairedBarList, StatTile } from './Charts.tsx'

interface LoadResult {
  key: string
  data: ClaimsDashboard | null
  error: string | null
}

/**
 * The claims dashboard: headline figures and charts for submitted claims, scoped by one date filter (when they
 * were last submitted). While new figures load, the previous ones stay on screen, dimmed.
 */
export function ClaimsDashboardView() {
  const [from, setFrom] = useState('')
  const [to, setTo] = useState('')
  const [result, setResult] = useState<LoadResult>({ key: '', data: null, error: null })

  const problem = filterProblem({ ...NO_FILTERS, from, to })
  const key = `${from}|${to}`
  const loading = problem === null && result.key !== key
  const data = result.data
  const error = problem ?? (loading ? null : result.error)

  useEffect(() => {
    if (filterProblem({ ...NO_FILTERS, from, to }) !== null) {
      return
    }
    let current = true
    getClaimsDashboard(from, to)
      .then((dashboard) => {
        if (current) {
          setResult({ key: `${from}|${to}`, data: dashboard, error: null })
        }
      })
      .catch((caught: unknown) => {
        if (current) {
          const message = caught instanceof ApiError ? caught.message : 'The dashboard could not be loaded.'
          setResult((previous) => ({ key: `${from}|${to}`, data: previous.data, error: message }))
        }
      })
    return () => {
      current = false
    }
  }, [from, to])

  function choosePreset(preset: DatePreset) {
    const range = presetRange(preset, todayInBrisbane())
    setFrom(range.from)
    setTo(range.to)
  }

  const activePreset = DATE_PRESETS.find((preset) => {
    const range = presetRange(preset.value, todayInBrisbane())
    return range.from === from && range.to === to
  })?.value

  return (
    <div className="dashboard">
      <div className="toolbar">
        <div className="preset-group" role="group" aria-label="Date range">
          {DATE_PRESETS.map((preset) => (
            <button
              key={preset.value}
              type="button"
              className="preset"
              aria-pressed={activePreset === preset.value}
              onClick={() => choosePreset(preset.value)}
            >
              {preset.label}
            </button>
          ))}
        </div>
        <label className="field field-inline">
          <span>From</span>
          <input type="date" value={from} onChange={(e) => setFrom(e.target.value)} />
        </label>
        <label className="field field-inline">
          <span>To</span>
          <input type="date" value={to} onChange={(e) => setTo(e.target.value)} />
        </label>
        <span className="muted">{loading ? 'Loading…' : 'Submitted claims only; dates are when they were submitted.'}</span>
      </div>

      {error && (
        <div className="error" role="alert">
          {error}
        </div>
      )}

      {data === null && !error && <p className="muted">Loading…</p>}

      {data && (
        <div className={loading ? 'dashboard-body is-loading' : 'dashboard-body'} aria-busy={loading}>
          <div className="stat-row">
            <StatTile label="Submitted claims" value={String(data.submitted)} />
            <StatTile label="Amount claimed" value={formatCompactMoney(data.amountClaimed)} note={formatMoney(data.amountClaimed)} />
            <StatTile label="Awaiting decision" value={String(data.awaitingDecision)} note="Under review now" />
            <StatTile label="Accepted" value={String(data.completed)} />
            <StatTile label="Sent back for rework" value={formatPercent(data.reworkRate)} note="At least once" />
            <StatTile
              label="Days to decision"
              value={data.averageDaysToDecision === null ? '-' : data.averageDaysToDecision.toFixed(1)}
              note="Average, submit to accept or cancel"
            />
            <StatTile label="Paid out" value={formatCompactMoney(data.paidOut)} note="Accepted payouts" />
          </div>

          {data.submitted === 0 ? (
            <p className="muted">No claims were submitted in this period.</p>
          ) : (
            <div className="chart-grid">
              <ChartCard
                title="Claims by status"
                subtitle="Number of claims"
                table={{
                  columns: ['Status', 'Claims', 'Amount claimed'],
                  rows: data.byStatus.map((s) => [s.label, String(s.count), formatMoney(s.amount)]),
                }}
              >
                <BarList
                  items={data.byStatus.map((s) => ({
                    label: s.label,
                    value: s.count,
                    valueText: String(s.count),
                    detail: `${formatMoney(s.amount)} claimed`,
                  }))}
                />
              </ChartCard>

              <ChartCard
                title="Claims submitted per month"
                subtitle="Number of claims"
                table={{
                  columns: ['Month', 'Claims', 'Amount claimed'],
                  rows: data.byMonth.map((m) => [m.label, String(m.count), formatMoney(m.amount)]),
                }}
              >
                <ColumnChart
                  unit="claims"
                  items={data.byMonth.map((m) => ({
                    label: m.label,
                    shortLabel: m.label.slice(0, 3),
                    value: m.count,
                    detail: `${formatMoney(m.amount)} claimed`,
                  }))}
                />
              </ChartCard>

              <ChartCard
                title="Claims by type"
                subtitle="Number of claims"
                table={{
                  columns: ['Type', 'Claims', 'Amount claimed'],
                  rows: data.byType.map((t) => [t.label, String(t.count), formatMoney(t.amountClaimed)]),
                }}
              >
                <BarList
                  items={[...data.byType]
                    .sort((a, b) => b.count - a.count)
                    .map((t) => ({
                      label: t.label,
                      value: t.count,
                      valueText: String(t.count),
                      detail: `${formatMoney(t.amountClaimed)} claimed`,
                    }))}
                />
              </ChartCard>

              <ChartCard
                title="Amount claimed and paid out, by type"
                subtitle="Dollars"
                legend={[
                  { label: 'Claimed', series: 1 },
                  { label: 'Paid out', series: 2 },
                ]}
                table={{
                  columns: ['Type', 'Claimed', 'Paid out'],
                  rows: data.byType.map((t) => [t.label, formatMoney(t.amountClaimed), formatMoney(t.paidOut)]),
                }}
              >
                <PairedBarList
                  firstName="Claimed"
                  secondName="Paid out"
                  items={data.byType.map((t) => ({
                    label: t.label,
                    first: t.amountClaimed,
                    second: t.paidOut,
                    firstText: formatCompactMoney(t.amountClaimed),
                    secondText: formatCompactMoney(t.paidOut),
                  }))}
                />
              </ChartCard>
            </div>
          )}
        </div>
      )}
    </div>
  )
}
