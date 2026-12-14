const AMOUNT_PATTERN = /^\d+(\.\d{1,2})?$/

export function isValidAmount(text) {
  return AMOUNT_PATTERN.test(text.trim()) && Number(text) >= 0.01
}

export function formatMoney(value) {
  return Number(value).toLocaleString(undefined, {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  })
}

export function formatDateTime(value) {
  // The API sends e.g. 2026-12-09T12:29:13.123456, so keep at most milliseconds
  const date = new Date(String(value).slice(0, 23))
  return date.toLocaleString(undefined, { dateStyle: 'medium', timeStyle: 'short' })
}