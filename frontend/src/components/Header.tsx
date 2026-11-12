import type { UserInfo } from '../types.ts'

interface HeaderProps {
  user: UserInfo
  onSignOut: () => void
}

/** The top bar: app name, the signed-in user and their role, and Sign out. */
export function Header({ user, onSignOut }: HeaderProps) {
  return (
    <header className="header">
      <div className="brand">
        <span className="brand-mark" aria-hidden="true">
          ✓
        </span>
        ClaimFlow
      </div>
      <div className="header-user">
        <div>
          {user.displayName}
          <small>{user.roleLabel}</small>
        </div>
        <button type="button" className="btn btn-secondary" onClick={onSignOut}>
          Sign out
        </button>
      </div>
    </header>
  )
}
