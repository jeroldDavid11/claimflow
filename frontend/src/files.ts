/** The file name endings that can be uploaded (the back end checks the file's content too). */
export const ALLOWED_ENDINGS = ['pdf', 'jpg', 'jpeg', 'png'] as const

/** The `accept` list for file inputs. */
export const ACCEPT = '.pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png'

/** The largest file accepted, in bytes (same as `app.files.max-size` on the back end). */
export const MAX_FILE_BYTES = 10 * 1024 * 1024

/** How many files one document may have (same as `app.files.max-per-document`). */
export const MAX_FILES_PER_DOCUMENT = 5

/**
 * A quick check before uploading, so an obvious mistake gets a message straight away.
 * Returns the message, or null when the file may be sent (the back end still checks its content).
 */
export function checkBeforeUpload(file: { name: string; size: number }): string | null {
  const dot = file.name.lastIndexOf('.')
  const ending = dot < 0 ? '' : file.name.slice(dot + 1).toLowerCase()
  if (!(ALLOWED_ENDINGS as readonly string[]).includes(ending)) {
    return 'Only PDF, JPG and PNG files can be uploaded.'
  }
  if (file.size === 0) {
    return 'The file is empty.'
  }
  if (file.size > MAX_FILE_BYTES) {
    return 'The file is bigger than 10 MB.'
  }
  return null
}

/** A file size for people, e.g. "600 B", "12.5 KB", "3.2 MB". */
export function formatSize(bytes: number): string {
  if (bytes < 1024) {
    return `${bytes} B`
  }
  if (bytes < 1024 * 1024) {
    return `${(bytes / 1024).toFixed(1)} KB`
  }
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
}
