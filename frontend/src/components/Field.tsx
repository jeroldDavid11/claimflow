import type { ReactNode } from 'react'

interface FieldProps {
  label: string
  problem?: string
  hint?: string
  children: ReactNode
}

/** A labelled form field with an optional hint and problem message. */
export function Field({ label, problem, hint, children }: FieldProps) {
  return (
    <label className={problem ? 'field field-invalid' : 'field'}>
      <span>{label}</span>
      {children}
      {hint && <small className="muted">{hint}</small>}
      {problem && <small className="field-error">{problem}</small>}
    </label>
  )
}
