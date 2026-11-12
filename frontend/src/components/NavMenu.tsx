import { seesAllClaims } from '../types.ts'
import type { Role } from '../types.ts'

/** The pages of the app. */
export type Page = 'claims' | 'payouts' | 'reports'

interface NavMenuProps {
  role: Role
  current: Page
  onNavigate: (page: Page) => void
}

/** The side menu. Reports is shown to the claims team and report readers only (the back end checks again). */
export function NavMenu({ role, current, onNavigate }: NavMenuProps) {
  const items: Array<{ page: Page; label: string }> = [
    { page: 'claims', label: 'Claims' },
    { page: 'payouts', label: 'Payouts' },
  ]
  if (seesAllClaims(role)) {
    items.push({ page: 'reports', label: 'Reports' })
  }
  return (
    <nav className="nav" aria-label="Main menu">
      {items.map((item) => (
        <button
          key={item.page}
          type="button"
          aria-current={current === item.page ? 'page' : undefined}
          onClick={() => onNavigate(item.page)}
        >
          {item.label}
        </button>
      ))}
    </nav>
  )
}
