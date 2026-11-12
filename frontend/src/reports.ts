import type { ReportFilters } from './types.ts'

/** No filters set. */
export const NO_FILTERS: ReportFilters = { from: '', to: '', status: '', type: '' }

/** The query string for a report: only the filters that are set. */
export function reportParams(filters: ReportFilters): URLSearchParams {
  const params = new URLSearchParams()
  for (const [name, value] of Object.entries(filters)) {
    if (value !== '') {
      params.set(name, value)
    }
  }
  return params
}

/** A problem with the filters to show before asking the back end, or null when they are fine. */
export function filterProblem(filters: ReportFilters): string | null {
  if (filters.from !== '' && filters.to !== '' && filters.from > filters.to) {
    return 'The "from" date must be on or before the "to" date.'
  }
  return null
}

/** The file name from a Content-Disposition header (the UTF-8 form first), or the fallback. */
export function fileNameFrom(header: string | null, fallback: string): string {
  const encoded = header?.match(/filename\*=UTF-8''([^;]+)/i)
  if (encoded) {
    try {
      return decodeURIComponent(encoded[1])
    } catch {
      // A malformed encoded name: fall through to the plain one
    }
  }
  const match = header?.match(/filename="?([^";]+)"?/)
  return match ? match[1] : fallback
}

/** Saves a downloaded file in the browser. */
export function saveFile(file: Blob, fileName: string): void {
  const url = URL.createObjectURL(file)
  const link = document.createElement('a')
  link.href = url
  link.download = fileName
  document.body.append(link)
  link.click()
  link.remove()
  URL.revokeObjectURL(url)
}

/** The quick date ranges the dashboard offers. */
export type DatePreset = 'all' | 'last30' | 'last90' | 'thisYear'

/** The quick date ranges with their labels, in display order. */
export const DATE_PRESETS: ReadonlyArray<{ value: DatePreset; label: string }> = [
  { value: 'all', label: 'All time' },
  { value: 'last30', label: 'Last 30 days' },
  { value: 'last90', label: 'Last 90 days' },
  { value: 'thisYear', label: 'This year' },
]

/** The from/to dates ("yyyy-mm-dd", "" = no limit) for a quick range, counting today (Brisbane) as day one. */
export function presetRange(preset: DatePreset, today: string): { from: string; to: string } {
  const back = (days: number) => {
    const date = new Date(`${today}T00:00:00Z`)
    date.setUTCDate(date.getUTCDate() - days)
    return date.toISOString().slice(0, 10)
  }
  switch (preset) {
    case 'all':
      return { from: '', to: '' }
    case 'last30':
      return { from: back(29), to: today }
    case 'last90':
      return { from: back(89), to: today }
    case 'thisYear':
      return { from: `${today.slice(0, 4)}-01-01`, to: today }
  }
}

/**
 * Round, readable gridline values from 0 up to at least the largest value (about 3 steps).
 * For counts (`wholeNumbers`), steps are never smaller than 1.
 */
export function niceTicks(max: number, wholeNumbers = false): number[] {
  if (max <= 0) {
    return [0, 1]
  }
  const rough = max / 3
  const magnitude = 10 ** Math.floor(Math.log10(rough))
  const nice = [1, 2, 2.5, 5, 10].map((m) => m * magnitude).find((s) => s >= rough) ?? 10 * magnitude
  const step = wholeNumbers ? Math.max(1, Math.ceil(nice)) : nice
  const ticks = [0]
  while (ticks[ticks.length - 1] < max) {
    ticks.push(ticks[ticks.length - 1] + step)
  }
  return ticks
}
