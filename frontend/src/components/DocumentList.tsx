import { useRef } from 'react'
import type { ReactNode } from 'react'
import { problemFor } from '../claimForm.ts'
import { formatDateTime } from '../format.ts'
import { ACCEPT, formatSize, MAX_FILES_PER_DOCUMENT } from '../files.ts'
import type { FileInfo, Option, Problem } from '../types.ts'

interface DocumentListProps {
  /** The documents needed, in display order. */
  documents: Option[]
  files: FileInfo[]
  /** Problems to show on a document's row (after Submit, or a refused upload). */
  problems: Problem[]
  /** The field prefix of "missing document" problems, e.g. `documentsProvided.` or `documents.`. */
  problemPrefix: string
  /** Whether the user may upload (the owner, while draft or rework). */
  canUpload: boolean
  busy: boolean
  onUpload: (documentType: string, file: File) => void
  onRemove: (file: FileInfo) => void
  onDownload: (file: FileInfo) => void
  /** An extra column (e.g. the claims team's decision on a payout document). */
  extra?: { heading: string; cell: (documentType: string) => ReactNode }
}

/** One document row's upload button (a styled label around a hidden file input). */
function UploadButton({ label, disabled, onPick }: { label: string; disabled: boolean; onPick: (file: File) => void }) {
  const input = useRef<HTMLInputElement>(null)
  return (
    <label className={disabled ? 'btn btn-light btn-small is-disabled' : 'btn btn-light btn-small'}>
      Upload file
      <input
        ref={input}
        type="file"
        className="visually-hidden"
        accept={ACCEPT}
        disabled={disabled}
        aria-label={`Upload a file for ${label}`}
        onChange={(e) => {
          const file = e.target.files?.[0]
          if (file) {
            onPick(file)
          }
          // Let the same file be picked again after a refusal
          if (input.current) {
            input.current.value = ''
          }
        }}
      />
    </label>
  )
}

/**
 * The documents a claim or payout needs, each with its uploaded files. Everyone who can see the record can
 * download; only the owner (while draft or rework) can upload and remove - the back end enforces the same.
 */
export function DocumentList({
  documents,
  files,
  problems,
  problemPrefix,
  canUpload,
  busy,
  onUpload,
  onRemove,
  onDownload,
  extra,
}: DocumentListProps) {
  return (
    <div className="table-wrap">
      <table className="document-table">
        <thead>
          <tr>
            <th>Document</th>
            <th>Files</th>
            {extra && <th>{extra.heading}</th>}
          </tr>
        </thead>
        <tbody>
          {documents.map((document) => {
            const own = files.filter((file) => file.documentType === document.code)
            const problem =
              problemFor(problems, `file.${document.code}`) ?? problemFor(problems, `${problemPrefix}${document.code}`)
            return (
              <tr key={document.code} className={problem ? 'row-invalid' : undefined}>
                <td className="wrap document-name">
                  <span className={own.length > 0 ? 'doc-state doc-provided' : 'doc-state doc-missing'}>
                    {own.length > 0 ? '✓ Provided' : 'Missing'}
                  </span>
                  <strong>{document.label}</strong>
                  {problem && <small className="field-error block">{problem}</small>}
                </td>
                <td className="wrap">
                  {own.length === 0 && <span className="muted">No file yet</span>}
                  <ul className="file-list">
                    {own.map((file) => (
                      <li key={file.id}>
                        <button type="button" className="link" onClick={() => onDownload(file)}>
                          {file.fileName}
                        </button>
                        <span className="muted">
                          {' '}
                          {formatSize(file.sizeBytes)} · {file.uploadedBy}, {formatDateTime(file.uploadedOn)}
                        </span>
                        {file.canRemove && (
                          <button
                            type="button"
                            className="link link-danger"
                            disabled={busy}
                            onClick={() => onRemove(file)}
                          >
                            Remove
                          </button>
                        )}
                      </li>
                    ))}
                  </ul>
                  {canUpload && own.length < MAX_FILES_PER_DOCUMENT && (
                    <UploadButton
                      label={document.label}
                      disabled={busy}
                      onPick={(file) => onUpload(document.code, file)}
                    />
                  )}
                </td>
                {extra && <td>{extra.cell(document.code)}</td>}
              </tr>
            )
          })}
        </tbody>
      </table>
    </div>
  )
}
