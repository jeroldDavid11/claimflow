import type { ReactNode } from 'react'
import { niceTicks } from '../reports.ts'

/*
 * Small, dependency-free charts for the dashboard, drawn with HTML and CSS (no chart library).
 * Colours are theme tokens (--cf-chart-1 / --cf-chart-2, a validated colour-blind-safe pair). Every mark is
 * focusable and shows a tooltip on hover and focus, and every chart card has a table view, so no value depends
 * on colour or on hovering.
 */

interface StatTileProps {
  label: string
  value: string
  note?: string
}

/** One headline figure: label, value and an optional note. */
export function StatTile({ label, value, note }: StatTileProps) {
  return (
    <div className="stat-tile">
      <span className="stat-label">{label}</span>
      <span className="stat-value">{value}</span>
      {note && <span className="stat-note">{note}</span>}
    </div>
  )
}

interface ChartCardProps {
  title: string
  subtitle?: string
  /** A legend, for charts with two or more series. */
  legend?: Array<{ label: string; series: 1 | 2 }>
  /** The same numbers as a table (columns, then rows of text). */
  table: { columns: string[]; rows: string[][] }
  children: ReactNode
}

/** A chart with its title, legend and a "Show as table" view of the same numbers. */
export function ChartCard({ title, subtitle, legend, table, children }: ChartCardProps) {
  return (
    <figure className="chart-card">
      <figcaption>
        <span className="chart-title">{title}</span>
        {subtitle && <span className="chart-subtitle">{subtitle}</span>}
      </figcaption>
      {legend && (
        <ul className="chart-legend">
          {legend.map((item) => (
            <li key={item.label}>
              <span className={`swatch series-${item.series}`} aria-hidden="true" />
              {item.label}
            </li>
          ))}
        </ul>
      )}
      {children}
      <details className="chart-table">
        <summary>Show as table</summary>
        <table>
          <thead>
            <tr>
              {table.columns.map((column, index) => (
                <th key={column} className={index === 0 ? undefined : 'amount'}>
                  {column}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {table.rows.map((row) => (
              <tr key={row[0]}>
                {row.map((cell, index) => (
                  // Cells have no ID; a row's cells never reorder
                  <td key={index} className={index === 0 ? undefined : 'amount'}>
                    {cell}
                  </td>
                ))}
              </tr>
            ))}
          </tbody>
        </table>
      </details>
    </figure>
  )
}

/** A tooltip for one mark: the value leads, the label follows. Shown on hover and focus by CSS. */
function Tip({ value, label }: { value: string; label: string }) {
  return (
    <span className="chart-tip" role="tooltip">
      <strong>{value}</strong>
      <span>{label}</span>
    </span>
  )
}

export interface BarItem {
  label: string
  value: number
  /** The value as shown at the bar's tip, e.g. "4". */
  valueText: string
  /** Extra detail for the tooltip, e.g. "$21,075.50 claimed". */
  detail: string
}

/** Horizontal bars on one baseline, one hue, the value at each tip. Bars at zero draw nothing. */
export function BarList({ items }: { items: BarItem[] }) {
  const max = Math.max(...items.map((item) => item.value), 0)
  return (
    <div className="bar-list">
      {items.map((item) => (
        <div key={item.label} className="bar-row">
          <span className="bar-label">{item.label}</span>
          <span className="bar-track" tabIndex={0} aria-label={`${item.label}: ${item.valueText}, ${item.detail}`}>
            {item.value > 0 && (
              <span className="bar series-1" style={{ width: `${(item.value / max) * 100}%` }} />
            )}
            <span className="bar-value">{item.valueText}</span>
            <Tip value={item.valueText} label={`${item.label} · ${item.detail}`} />
          </span>
        </div>
      ))}
    </div>
  )
}

export interface PairedItem {
  label: string
  first: number
  second: number
  firstText: string
  secondText: string
}

interface PairedBarListProps {
  items: PairedItem[]
  firstName: string
  secondName: string
}

/** Two horizontal bars per row on one shared scale (series 1 above series 2), the value at each non-zero tip. */
export function PairedBarList({ items, firstName, secondName }: PairedBarListProps) {
  const max = Math.max(...items.flatMap((item) => [item.first, item.second]), 0)
  const bar = (value: number, text: string, series: 1 | 2, name: string, label: string) => (
    <span className="bar-track bar-track-thin" tabIndex={0} aria-label={`${label}, ${name}: ${text}`}>
      {value > 0 && <span className={`bar series-${series}`} style={{ width: `${(value / max) * 100}%` }} />}
      {value > 0 && <span className="bar-value">{text}</span>}
      <Tip value={text} label={`${label} · ${name}`} />
    </span>
  )
  return (
    <div className="bar-list">
      {items.map((item) => (
        <div key={item.label} className="bar-row">
          <span className="bar-label">{item.label}</span>
          <span className="bar-pair">
            {bar(item.first, item.firstText, 1, firstName, item.label)}
            {bar(item.second, item.secondText, 2, secondName, item.label)}
          </span>
        </div>
      ))}
    </div>
  )
}

export interface ColumnItem {
  label: string
  shortLabel: string
  value: number
  detail: string
}

/**
 * Columns over time on one baseline with round gridlines. Only the highest and the latest columns are labelled;
 * every column shows its value on hover and focus.
 */
export function ColumnChart({ items, unit }: { items: ColumnItem[]; unit: string }) {
  const ticks = niceTicks(Math.max(...items.map((item) => item.value), 0), true)
  const top = ticks[ticks.length - 1]
  const peak = items.reduce((best, item, index) => (item.value > items[best].value ? index : best), 0)
  return (
    <div className="column-chart">
      <div className="column-plot">
        {ticks.map((tick) => (
          <span key={tick} className="gridline" style={{ bottom: `${(tick / top) * 100}%` }}>
            <span className="tick-label">{tick}</span>
          </span>
        ))}
        <div className="columns">
          {items.map((item, index) => (
            <div
              key={item.label}
              className="column-slot"
              tabIndex={0}
              aria-label={`${item.label}: ${item.value} ${unit}, ${item.detail}`}
            >
              {item.value > 0 && (
                <span className="column series-1" style={{ height: `${(item.value / top) * 100}%` }}>
                  {(index === peak || index === items.length - 1) && (
                    <span className="column-value">{item.value}</span>
                  )}
                </span>
              )}
              <Tip value={`${item.value} ${unit}`} label={`${item.label} · ${item.detail}`} />
            </div>
          ))}
        </div>
      </div>
      <div className="column-axis">
        {items.map((item) => (
          <span key={item.label}>{item.shortLabel}</span>
        ))}
      </div>
    </div>
  )
}
