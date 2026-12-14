import { useEffect, useState } from 'react'
import { getTransactions } from '../api/endpoints'
import TransactionList from '../components/TransactionList'

const PAGE_SIZE = 10

export default function HistoryPage() {
  const [page, setPage] = useState(0)
  const [result, setResult] = useState(null)
  const [error, setError] = useState('')

  useEffect(() => {
    let cancelled = false   // ignore answers that arrive after we left this page number
    getTransactions(page, PAGE_SIZE)
      .then((data) => {
        if (!cancelled) {
          setResult(data)
          setError('')
        }
      })
      .catch((err) => {
        if (!cancelled) setError(err.message)
      })
    return () => {
      cancelled = true
    }
  }, [page])

  const loading = result === null && !error

  return (
    <>
      <h1>Transaction history</h1>
      {error && <p className="alert alert-error">{error}</p>}
      {loading && <p className="muted">Loading…</p>}

      {result && (
        <section className="card">
          <TransactionList transactions={result.content} />
          <div className="pager">
            <button className="btn btn-outline" disabled={page === 0}
                    onClick={() => setPage((p) => p - 1)}>
              Previous
            </button>
            <span className="muted">
              Page {page + 1} of {Math.max(result.totalPages, 1)}
            </span>
            <button className="btn btn-outline" disabled={page + 1 >= result.totalPages}
                    onClick={() => setPage((p) => p + 1)}>
              Next
            </button>
          </div>
        </section>
      )}
    </>
  )
}