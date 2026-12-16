import { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { createPaymentOrder, getTransactions, getWallet } from '../api/endpoints'
import TransactionList from '../components/TransactionList'
import { useAuth } from '../context/useAuth'
import { formatMoney, isValidAmount } from '../utils/format'

export default function DashboardPage() {
  const { user } = useAuth()
  const navigate = useNavigate()

  const [wallet, setWallet] = useState(null)
  const [recent, setRecent] = useState([])
  const [loading, setLoading] = useState(true)
  const [loadError, setLoadError] = useState('')

  const [amount, setAmount] = useState('')
  const [topUpError, setTopUpError] = useState('')
  const [starting, setStarting] = useState(false)

  useEffect(() => {
    let cancelled = false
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
  }, [])

  const handleTopUp = async (event) => {
    event.preventDefault()
    setTopUpError('')

    if (!isValidAmount(amount)) {
      setTopUpError('Enter a valid amount, for example 25 or 25.50')
      return
    }

    setStarting(true)
    try {
      const order = await createPaymentOrder(Number(amount))
      navigate(`/checkout/${order.orderId}`)
    } catch (err) {
      setTopUpError(err.message)
      setStarting(false)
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

        <form className="card" onSubmit={handleTopUp}>
          <h2>Add money</h2>
          <p className="muted small">
            You will be taken to a payment page. Money is added only after the payment is confirmed.
          </p>
          <label htmlFor="amount">Amount</label>
          <input id="amount" inputMode="decimal" placeholder="0.00"
                 value={amount} onChange={(e) => setAmount(e.target.value)} />
          {topUpError && <p className="alert alert-error">{topUpError}</p>}
          <button className="btn" disabled={starting}>
            {starting ? 'Creating payment…' : 'Continue to payment'}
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