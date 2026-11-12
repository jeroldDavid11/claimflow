import { describe, expect, it } from 'vitest'
import { checkBeforeUpload, formatSize, MAX_FILE_BYTES } from './files.ts'

describe('checkBeforeUpload', () => {
  it('lets PDF, JPG and PNG files through, in any case', () => {
    expect(checkBeforeUpload({ name: 'invoice.PDF', size: 1000 })).toBeNull()
    expect(checkBeforeUpload({ name: 'photo.jpeg', size: 1000 })).toBeNull()
    expect(checkBeforeUpload({ name: 'photo.jpg', size: 1000 })).toBeNull()
    expect(checkBeforeUpload({ name: 'scan.png', size: MAX_FILE_BYTES })).toBeNull()
  })
  it('refuses other kinds, empty files and files over 10 MB', () => {
    expect(checkBeforeUpload({ name: 'setup.exe', size: 1000 })).toBe('Only PDF, JPG and PNG files can be uploaded.')
    expect(checkBeforeUpload({ name: 'noending', size: 1000 })).not.toBeNull()
    expect(checkBeforeUpload({ name: 'a.pdf', size: 0 })).toBe('The file is empty.')
    expect(checkBeforeUpload({ name: 'a.pdf', size: MAX_FILE_BYTES + 1 })).toBe('The file is bigger than 10 MB.')
  })
})

describe('formatSize', () => {
  it('uses B, KB and MB', () => {
    expect(formatSize(600)).toBe('600 B')
    expect(formatSize(12800)).toBe('12.5 KB')
    expect(formatSize(3355443)).toBe('3.2 MB')
  })
})
