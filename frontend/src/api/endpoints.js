import { request } from './client'

export const registerUser = (fullName, email, password) =>
  request('/auth/register', { method: 'POST', body: { fullName, email, password } })

export const loginUser = (email, password) =>
  request('/auth/login', { method: 'POST', body: { email, password } })

export const getWallet = () => request('/wallet')

export const deposit = (amount) =>
  request('/wallet/deposit', { method: 'POST', body: { amount } })

export const transfer = (receiverEmail, amount) =>
  request('/wallet/transfer', { method: 'POST', body: { receiverEmail, amount } })

export const getTransactions = (page = 0, size = 10) =>
  request('/wallet/transactions', { params: { page, size } })