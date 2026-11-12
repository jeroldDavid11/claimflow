import { useEffect, useState } from 'react'
import {
  ApiError,
  downloadFile,
  listClaimFiles,
  listPayoutFiles,
  removeFile,
  uploadClaimFile,
  uploadPayoutFile,
} from './api.ts'
import { checkBeforeUpload } from './files.ts'
import { saveFile } from './reports.ts'
import type { FileInfo, Problem } from './types.ts'

/** What the page tells the hook, so messages and the busy state stay in one place. */
interface FileCallbacks {
  setBusy: (busy: boolean) => void
  /** Shows a message: `ok` after a change, `error` when something failed. */
  notify: (kind: 'ok' | 'error', text: string) => void
  /** Points the user at a refused upload (the back end's problems). */
  showProblems: (problems: Problem[]) => void
  /** Reloads the claim or payout after a change (its documents and problems follow the files). */
  reloadParent: () => Promise<void>
}

/** A claim's or payout's files, with upload, remove and download. */
export interface DocumentFiles {
  files: FileInfo[]
  upload: (documentType: string, file: File) => Promise<void>
  remove: (file: FileInfo) => Promise<void>
  download: (file: FileInfo) => Promise<void>
}

/**
 * Loads and changes the files of a saved claim or payout (`id` null: not saved yet, no files). The back end
 * checks every rule again; the quick checks here only give faster messages.
 */
export function useDocumentFiles(kind: 'claim' | 'payout', id: number | null, callbacks: FileCallbacks): DocumentFiles {
  const [loaded, setLoaded] = useState<{ id: number; files: FileInfo[] } | null>(null)
  const files = loaded !== null && loaded.id === id ? loaded.files : []

  useEffect(() => {
    if (id === null) {
      return
    }
    let current = true
    const list = kind === 'claim' ? listClaimFiles : listPayoutFiles
    list(id)
      .then((rows) => {
        if (current) {
          setLoaded({ id, files: rows })
        }
      })
      .catch(() => {
        if (current) {
          setLoaded({ id, files: [] })
        }
      })
    return () => {
      current = false
    }
  }, [kind, id])

  async function refresh() {
    if (id === null) {
      return
    }
    const list = kind === 'claim' ? listClaimFiles : listPayoutFiles
    const [rows] = await Promise.all([list(id), callbacks.reloadParent()])
    setLoaded({ id, files: rows })
  }

  async function guarded(action: () => Promise<void>, fallback: string) {
    callbacks.setBusy(true)
    try {
      await action()
    } catch (caught) {
      if (caught instanceof ApiError && caught.problems.length > 0) {
        callbacks.showProblems(caught.problems)
        callbacks.notify('error', caught.problems[0].message)
      } else {
        callbacks.notify('error', caught instanceof ApiError ? caught.message : fallback)
      }
    } finally {
      callbacks.setBusy(false)
    }
  }

  return {
    files,
    upload: (documentType, file) =>
      guarded(async () => {
        const problem = checkBeforeUpload(file)
        if (problem !== null) {
          callbacks.notify('error', problem)
          return
        }
        if (id === null) {
          return
        }
        const stored =
          kind === 'claim'
            ? await uploadClaimFile(id, documentType, file)
            : await uploadPayoutFile(id, documentType, file)
        await refresh()
        callbacks.showProblems([])
        callbacks.notify('ok', `Uploaded ${stored.fileName}.`)
      }, 'The file could not be uploaded.'),
    remove: (file) =>
      guarded(async () => {
        if (!window.confirm(`Remove ${file.fileName}?`)) {
          return
        }
        await removeFile(file.id)
        await refresh()
        callbacks.notify('ok', `Removed ${file.fileName}.`)
      }, 'The file could not be removed.'),
    download: (file) =>
      guarded(async () => {
        const { file: blob, fileName } = await downloadFile(file.id)
        saveFile(blob, fileName)
      }, 'The file could not be downloaded.'),
  }
}
