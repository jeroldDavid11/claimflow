import { useCallback, useEffect, useState } from 'react'
import { getMe, logout } from './api.ts'
import { Footer } from './components/Footer.tsx'
import { Header } from './components/Header.tsx'
import { NavMenu } from './components/NavMenu.tsx'
import type { Page } from './components/NavMenu.tsx'
import { ClaimListPage } from './pages/ClaimListPage.tsx'
import { ClaimPage } from './pages/ClaimPage.tsx'
import { LoginPage } from './pages/LoginPage.tsx'
import { PayoutListPage } from './pages/PayoutListPage.tsx'
import { PayoutPage } from './pages/PayoutPage.tsx'
import { ReportsPage } from './pages/ReportsPage.tsx'
import type { PayoutTarget } from './pages/PayoutPage.tsx'
import type { UserInfo } from './types.ts'

/** The app: the sign-in screen when signed out, otherwise the shell (header, menu, page, footer). */
export default function App() {
  // undefined = still checking, null = signed out
  const [user, setUser] = useState<UserInfo | null | undefined>(undefined)
  const [page, setPage] = useState<Page>('claims')
  // The claim open on the Claims page: an ID, 'new' for a new claim, or null for the list
  const [openClaim, setOpenClaim] = useState<number | 'new' | null>(null)
  // The payout open on the Payouts page, or null for the list
  const [openPayout, setOpenPayout] = useState<PayoutTarget | null>(null)
  const [error, setError] = useState<string | null>(null)

  const loadUser = useCallback(() => {
    getMe()
      .then((me) => {
        setUser(me)
        setError(null)
      })
      .catch(() => {
        setUser(null)
        setError('ClaimFlow is not reachable. Is the back end running?')
      })
  }, [])

  useEffect(loadUser, [loadUser])

  async function signOut() {
    await logout()
    setPage('claims')
    setOpenClaim(null)
    setOpenPayout(null)
    setUser(null)
  }

  function navigate(next: Page) {
    setPage(next)
    setOpenClaim(null)
    setOpenPayout(null)
  }

  /** Opens a payout (or a new one) on the Payouts page, e.g. from a claim. */
  function showPayout(target: PayoutTarget) {
    setPage('payouts')
    setOpenClaim(null)
    setOpenPayout(target)
  }

  if (user === undefined) {
    return <p className="muted" style={{ padding: 'var(--cf-gap)' }}>Loading…</p>
  }

  if (user === null) {
    return (
      <>
        {error && (
          <div className="error" role="alert">
            {error}
          </div>
        )}
        <LoginPage onSignedIn={loadUser} />
      </>
    )
  }

  return (
    <div className="shell">
      <Header user={user} onSignOut={signOut} />
      <NavMenu role={user.role} current={page} onNavigate={navigate} />
      <main className="main">
        {page === 'claims' && openClaim === null && (
          <ClaimListPage user={user} onOpen={setOpenClaim} onNew={() => setOpenClaim('new')} />
        )}
        {page === 'claims' && openClaim !== null && (
          <ClaimPage
            key={String(openClaim)}
            claimId={openClaim === 'new' ? null : openClaim}
            onClose={() => setOpenClaim(null)}
            onOpenPayout={(id) => showPayout({ kind: 'open', id })}
            onNewPayout={(claimId) => showPayout({ kind: 'new', claimId })}
          />
        )}
        {page === 'payouts' && openPayout === null && (
          <PayoutListPage user={user} onOpen={(id) => setOpenPayout({ kind: 'open', id })} />
        )}
        {page === 'payouts' && openPayout !== null && (
          <PayoutPage
            key={openPayout.kind === 'open' ? `open-${openPayout.id}` : `new-${openPayout.claimId}`}
            target={openPayout}
            onClose={() => setOpenPayout(null)}
          />
        )}
        {page === 'reports' && <ReportsPage />}
      </main>
      <Footer />
    </div>
  )
}
