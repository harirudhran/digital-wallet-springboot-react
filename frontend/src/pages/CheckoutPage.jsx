import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router'
import { getPaymentOrder, payMockOrder } from '../api/endpoints'
import { formatDateTime, formatMoney } from '../utils/format'

const RESULT_MESSAGES = {
  PAID: 'Payment confirmed. The money has been added to your wallet.',
  FAILED: 'The payment was declined. No money was added.',
  EXPIRED: 'This payment request expired. Please start a new one.',
}

export default function CheckoutPage() {
  const { orderId } = useParams()
  const [order, setOrder] = useState(null)
  const [error, setError] = useState('')
  const [paying, setPaying] = useState(false)

  useEffect(() => {
    let cancelled = false
    getPaymentOrder(orderId)
      .then((data) => {
        if (!cancelled) setOrder(data)
      })
      .catch((err) => {
        if (!cancelled) setError(err.message)
      })
    return () => {
      cancelled = true
    }
  }, [orderId])

  const handlePay = async (outcome) => {
    setError('')
    setPaying(true)
    try {
      setOrder(await payMockOrder(orderId, outcome))
    } catch (err) {
      setError(err.message)
    } finally {
      setPaying(false)
    }
  }

  if (!order && !error) {
    return <p className="muted">Loading payment…</p>
  }

  return (
    <>
      <h1>Checkout</h1>
      {error && <p className="alert alert-error">{error}</p>}

      {order && (
        <section className="card">
          <p className="label">
            Amount to pay <span className="badge">Demo checkout</span>
          </p>
          <p className="balance">{formatMoney(order.amount)}</p>
          <p className="muted small">
            Order {order.orderId}
            {order.status === 'CREATED' && <> · expires {formatDateTime(order.expiresAt)}</>}
          </p>

          {order.status === 'CREATED' ? (
            <>
              <p className="muted small">
                This page stands in for a payment provider such as Stripe or Razorpay.
                Your wallet is credited only when the provider confirms the payment to the server.
              </p>
              <div className="actions">
                <button className="btn" disabled={paying} onClick={() => handlePay('SUCCESS')}>
                  {paying ? 'Processing…' : 'Pay now'}
                </button>
                <button className="btn btn-outline" disabled={paying} onClick={() => handlePay('DECLINED')}>
                  Simulate declined payment
                </button>
              </div>
            </>
          ) : (
            <>
              <p className={order.status === 'PAID' ? 'alert alert-success' : 'alert alert-error'}>
                {RESULT_MESSAGES[order.status] ?? order.status}
              </p>
              <Link className="btn" to="/">Back to dashboard</Link>
            </>
          )}
        </section>
      )}
    </>
  )
}