import { useEffect, useState } from 'react'
import { getWallet, transfer } from '../api/endpoints'
import { formatMoney, isValidAmount } from '../utils/format'

export default function SendMoneyPage() {
  const [balance, setBalance] = useState(null)
  const [refreshKey, setRefreshKey] = useState(0)   // increase it to reload the balance
  const [receiverEmail, setReceiverEmail] = useState('')
  const [amount, setAmount] = useState('')
  const [error, setError] = useState('')
  const [success, setSuccess] = useState('')
  const [sending, setSending] = useState(false)

  useEffect(() => {
    let cancelled = false
    getWallet()
      .then((wallet) => {
        if (!cancelled) setBalance(wallet.balance)
      })
      .catch((err) => {
        if (!cancelled) setError(err.message)
      })
    return () => {
      cancelled = true
    }
  }, [refreshKey])

  const handleSubmit = async (event) => {
    event.preventDefault()
    setError('')
    setSuccess('')

    if (!isValidAmount(amount)) {
      setError('Enter a valid amount, for example 25 or 25.50')
      return
    }

    setSending(true)
    try {
      const tx = await transfer(receiverEmail.trim(), Number(amount))
      setSuccess(`Sent ${formatMoney(tx.amount)} to ${tx.counterpartyEmail}`)
      setReceiverEmail('')
      setAmount('')
      setRefreshKey((key) => key + 1)   // show the new balance
    } catch (err) {
      setError(err.message)
    } finally {
      setSending(false)
    }
  }

  return (
    <>
      <h1>Send money</h1>
      <form className="card" onSubmit={handleSubmit}>
        <p className="label">
          Available balance:{' '}
          <strong>{balance === null ? '…' : formatMoney(balance)}</strong>
        </p>

        <label htmlFor="receiver">Receiver's email</label>
        <input id="receiver" type="email" required placeholder="friend@example.com"
               value={receiverEmail} onChange={(e) => setReceiverEmail(e.target.value)} />

        <label htmlFor="amount">Amount</label>
        <input id="amount" inputMode="decimal" placeholder="0.00"
               value={amount} onChange={(e) => setAmount(e.target.value)} />

        {error && <p className="alert alert-error">{error}</p>}
        {success && <p className="alert alert-success">{success}</p>}

        <button className="btn" disabled={sending}>
          {sending ? 'Sending…' : 'Send money'}
        </button>
      </form>
    </>
  )
}