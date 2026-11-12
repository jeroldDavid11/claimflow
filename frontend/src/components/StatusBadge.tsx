interface StatusBadgeProps {
  /** A claim or payout status code; each has a colour token in the theme. */
  status: string
  label: string
}

/** A coloured pill for a claim or payout status (colours are theme tokens per status). */
export function StatusBadge({ status, label }: StatusBadgeProps) {
  return <span className={`badge badge-${status}`}>{label}</span>
}
