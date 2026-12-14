import { useCallback, useEffect, useMemo, useState } from 'react'
import { TOKEN_KEY, USER_KEY } from '../api/client'
import { loginUser, registerUser } from '../api/endpoints'
import { AuthContext } from './authContext'

function readStoredUser() {
  try {
    const token = localStorage.getItem(TOKEN_KEY)
    const raw = localStorage.getItem(USER_KEY)
    return token && raw ? JSON.parse(raw) : null
  } catch {
    return null
  }
}

export function AuthProvider({ children }) {
  const [user, setUser] = useState(readStoredUser)

  const saveSession = useCallback((auth) => {
    const profile = { email: auth.email, fullName: auth.fullName }
    localStorage.setItem(TOKEN_KEY, auth.accessToken)
    localStorage.setItem(USER_KEY, JSON.stringify(profile))
    setUser(profile)
  }, [])

  const login = useCallback(
    async (email, password) => saveSession(await loginUser(email, password)),
    [saveSession],
  )

  const register = useCallback(
    async (fullName, email, password) => saveSession(await registerUser(fullName, email, password)),
    [saveSession],
  )

  const logout = useCallback(() => {
    localStorage.removeItem(TOKEN_KEY)
    localStorage.removeItem(USER_KEY)
    setUser(null)
  }, [])

  // The API client fires this when the server rejects our token (e.g. it expired)
  useEffect(() => {
    window.addEventListener('auth:logout', logout)
    return () => window.removeEventListener('auth:logout', logout)
  }, [logout])

  const value = useMemo(
    () => ({ user, isAuthenticated: user !== null, login, register, logout }),
    [user, login, register, logout],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
