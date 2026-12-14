import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { deposit, getTransactions, getWallet } from '../api/endpoints'
import TransactionList from '../components/TransactionList'
import { useAuth } from '../context/useAuth'
import { formatMoney, isValidAmount } from '../utils/format'

export default function DashboardPage() {
  const { user } = useAuth()

  const [wallet, setWallet] = useState(null)
  const [recent, setRecent] = useState([])
  const [loading, setLoading] = useState(true)
  const [loadError, setLoadError] = useState('')
  const [refreshKey, setRefreshKey] = useState(0)   // increase it to reload the data

  const [amount, setAmount] = useState('')
  const [depositError, setDepositError] = useState('')
  const [depositMessage, setDepositMessage] = useState('')
  const [depositing, setDepositing] = useState(false)

  useEffect(() => {
    let cancelled = false   // ignore answers that arrive after the page was left
    Promise.all([getWallet(), getTransactions(0, 5)])
      .then(([walletData, history]) => {
        if (cancelled) return
        setWallet(walletData)
        setRecent(history.content)
        setLoadError('')
      })
      .catch((err) => {
        if (!cancelled) setLoadError(err.message)
      })
      .finally(() => {
        if (!cancelled) setLoading(false)
      })
    return () => {
      cancelled = true
    }
  }, [refreshKey])

  const handleDeposit = async (event) => {
    event.preventDefault()
    setDepositError('')
    setDepositMessage('')

    if (!isValidAmount(amount)) {
      setDepositError('Enter a valid amount, for example 25 or 25.50')
      return
    }

    setDepositing(true)
    try {
      await deposit(Number(amount))
      setAmount('')
      setDepositMessage('Money added to your wallet')
      setRefreshKey((key) => key + 1)   // reload balance and recent activity
    } catch (err) {
      setDepositError(err.message)
    } finally {
      setDepositing(false)
    }
  }

  if (loading) {
    return <p className="muted">Loading your wallet…</p>
  }

  return (
    <>
      <h1>Welcome, {user?.fullName}</h1>
      {loadError && <p className="alert alert-error">{loadError}</p>}

      <section className="grid">
        <div className="card balance-card">
          <p className="label">
            Available balance <span className="badge">Demo money</span>
          </p>
          <p className="balance">{wallet ? formatMoney(wallet.balance) : '—'}</p>
          <Link className="btn" to="/send">Send money</Link>
        </div>

        <form className="card" onSubmit={handleDeposit}>
          <h2>Add money</h2>
          <label htmlFor="amount">Amount</label>
          <input id="amount" inputMode="decimal" placeholder="0.00"
                 value={amount} onChange={(e) => setAmount(e.target.value)} />
          {depositError && <p className="alert alert-error">{depositError}</p>}
          {depositMessage && <p className="alert alert-success">{depositMessage}</p>}
          <button className="btn" disabled={depositing}>
            {depositing ? 'Adding…' : 'Add money'}
          </button>
        </form>
      </section>

      <section className="card">
        <div className="card-header">
          <h2>Recent activity</h2>
          <Link to="/history">View all</Link>
        </div>
        <TransactionList transactions={recent} />
      </section>
    </>
  )
}