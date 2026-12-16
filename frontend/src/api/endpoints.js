import { request } from './client'

export const registerUser = (fullName, email, password) =>
  request('/auth/register', { method: 'POST', body: { fullName, email, password } })

export const loginUser = (email, password) =>
  request('/auth/login', { method: 'POST', body: { email, password } })

export const getWallet = () => request('/wallet')

export const transfer = (receiverEmail, amount) =>
  request('/wallet/transfer', { method: 'POST', body: { receiverEmail, amount } })

export const getTransactions = (page = 0, size = 10) =>
  request('/wallet/transactions', { params: { page, size } })

export const createPaymentOrder = (amount) =>
  request('/payments/orders', { method: 'POST', body: { amount } })

export const getPaymentOrder = (orderId) =>
  request(`/payments/orders/${encodeURIComponent(orderId)}`)

// Demo checkout only: stands in for the hosted page of Stripe or Razorpay
export const payMockOrder = (orderId, outcome) =>
  request(`/mock-gateway/orders/${encodeURIComponent(orderId)}/pay`, {
    method: 'POST',
    body: { outcome },
  })