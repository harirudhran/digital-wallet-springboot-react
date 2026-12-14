import { formatDateTime, formatMoney } from '../utils/format'

function describe(tx) {
  if (tx.type === 'DEPOSIT') return 'Deposit'
  return tx.direction === 'CREDIT'
    ? `Received from ${tx.counterpartyEmail}`
    : `Sent to ${tx.counterpartyEmail}`
}

export default function TransactionList({ transactions }) {
  if (transactions.length === 0) {
    return <p className="muted">No transactions yet.</p>
  }

  return (
    <ul className="tx-list">
      {transactions.map((tx) => {
        const isCredit = tx.direction === 'CREDIT'
        return (
          <li key={tx.reference} className="tx-item">
            <div>
              <p className="tx-title">{describe(tx)}</p>
              <p className="muted small">
                {formatDateTime(tx.createdAt)} · {tx.status}
              </p>
            </div>
            <p className={isCredit ? 'amount amount-credit' : 'amount amount-debit'}>
              {isCredit ? '+' : '−'}{formatMoney(tx.amount)}
            </p>
          </li>
        )
      })}
    </ul>
  )
}
