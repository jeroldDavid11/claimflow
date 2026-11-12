import { describe, expect, it } from 'vitest'
import { fileNameFrom, filterProblem, niceTicks, NO_FILTERS, presetRange, reportParams } from './reports.ts'

describe('reportParams', () => {
  it('sends only the filters that are set', () => {
    expect(reportParams({ ...NO_FILTERS, from: '2026-10-01', status: 'REWORK' }).toString()).toBe(
      'from=2026-10-01&status=REWORK',
    )
  })
  it('sends nothing when no filter is set', () => {
    expect(reportParams(NO_FILTERS).toString()).toBe('')
  })
})

describe('filterProblem', () => {
  it('refuses dates the wrong way round', () => {
    expect(filterProblem({ ...NO_FILTERS, from: '2026-10-02', to: '2026-10-01' })).not.toBeNull()
  })
  it('accepts the same day, one date only, or none', () => {
    expect(filterProblem({ ...NO_FILTERS, from: '2026-10-01', to: '2026-10-01' })).toBeNull()
    expect(filterProblem({ ...NO_FILTERS, to: '2026-10-01' })).toBeNull()
    expect(filterProblem(NO_FILTERS)).toBeNull()
  })
})

describe('fileNameFrom', () => {
  it('reads the quoted file name', () => {
    expect(fileNameFrom('attachment; filename="ClaimFlow-claims-20261112-171500.csv"', 'x.csv')).toBe(
      'ClaimFlow-claims-20261112-171500.csv',
    )
  })
  it('reads an unquoted file name', () => {
    expect(fileNameFrom('attachment; filename=report.csv', 'x.csv')).toBe('report.csv')
  })
  it('prefers the UTF-8 file name', () => {
    expect(
      fileNameFrom("attachment; filename=\"=?UTF-8?Q?x?=\"; filename*=UTF-8''kitchen%20photos.pdf", 'x.csv'),
    ).toBe('kitchen photos.pdf')
  })
  it('falls back when there is no header', () => {
    expect(fileNameFrom(null, 'x.csv')).toBe('x.csv')
  })
})

describe('presetRange', () => {
  it('counts today as day one', () => {
    expect(presetRange('last30', '2026-11-12')).toEqual({ from: '2026-10-14', to: '2026-11-12' })
    expect(presetRange('last90', '2026-11-12')).toEqual({ from: '2026-08-15', to: '2026-11-12' })
  })
  it('starts this year on 1 January, and all time has no limits', () => {
    expect(presetRange('thisYear', '2026-11-12')).toEqual({ from: '2026-01-01', to: '2026-11-12' })
    expect(presetRange('all', '2026-11-12')).toEqual({ from: '', to: '' })
  })
  it('crosses a year boundary', () => {
    expect(presetRange('last30', '2027-01-10')).toEqual({ from: '2026-12-12', to: '2027-01-10' })
  })
})

describe('niceTicks', () => {
  it('uses round steps that reach the largest value', () => {
    expect(niceTicks(5, true)).toEqual([0, 2, 4, 6])
    expect(niceTicks(78280)).toEqual([0, 50000, 100000])
    expect(niceTicks(60)).toEqual([0, 20, 40, 60])
  })
  it('never steps by fractions for counts', () => {
    expect(niceTicks(1, true)).toEqual([0, 1])
    expect(niceTicks(2, true)).toEqual([0, 1, 2])
  })
  it('still draws a scale when everything is zero', () => {
    expect(niceTicks(0)).toEqual([0, 1])
  })
})

