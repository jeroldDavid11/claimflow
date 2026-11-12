import type { StepState } from '../claimForm.ts'

interface StepBarProps {
  steps: ReadonlyArray<{ step: number; label: string }>
  current: number
  stateOf: (step: number) => StepState
  onSelect: (step: number) => void
}

/** The clickable step bar: a tick on complete steps, a red marker on steps with problems. */
export function StepBar({ steps, current, stateOf, onSelect }: StepBarProps) {
  return (
    <ol className="step-bar">
      {steps.map(({ step, label }) => {
        const state = stateOf(step)
        const marker = state === 'done' ? '✓' : state === 'error' ? '!' : String(step)
        return (
          <li key={step}>
            <button
              type="button"
              className={`step step-${state}`}
              aria-current={current === step ? 'step' : undefined}
              onClick={() => onSelect(step)}
            >
              <span className="step-marker" aria-hidden="true">
                {marker}
              </span>
              <span>
                {label}
                {state === 'error' && <span className="visually-hidden"> (has problems)</span>}
                {state === 'done' && <span className="visually-hidden"> (complete)</span>}
              </span>
            </button>
          </li>
        )
      })}
    </ol>
  )
}
