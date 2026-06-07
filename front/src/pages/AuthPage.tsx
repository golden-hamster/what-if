import { useMutation } from '@tanstack/react-query'
import type { ChangeEvent, FormEvent } from 'react'
import { useState } from 'react'
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom'
import { login, signup } from '../shared/api/authApi'
import type { AuthResponse } from '../shared/api/authApi'
import { ApiError } from '../shared/api/httpClient'
import { useAuth } from '../shared/auth/useAuth'

type AuthMode = 'login' | 'signup'

interface AuthFormValues {
  nickname: string
  password: string
  username: string
}

const initialFormValues: AuthFormValues = {
  nickname: '',
  password: '',
  username: '',
}

export function AuthPage() {
  const navigate = useNavigate()
  const location = useLocation()
  const { isAuthenticated, signIn } = useAuth()
  const [mode, setMode] = useState<AuthMode>('login')
  const [formValues, setFormValues] = useState<AuthFormValues>(initialFormValues)
  const redirectPath = getRedirectPath(location.state)

  const authMutation = useMutation<AuthResponse, Error>({
    mutationFn: () => {
      if (mode === 'signup') {
        return signup(formValues)
      }

      return login({
        password: formValues.password,
        username: formValues.username,
      })
    },
    onSuccess: (response) => {
      signIn(response)
      navigate(redirectPath, { replace: true })
    },
  })

  if (isAuthenticated) {
    return <Navigate replace to="/simulation" />
  }

  function handleModeChange(nextMode: AuthMode) {
    setMode(nextMode)
    authMutation.reset()
  }

  function handleInputChange(event: ChangeEvent<HTMLInputElement>) {
    const fieldName = event.currentTarget.name as keyof AuthFormValues
    const { value } = event.currentTarget

    setFormValues((currentValues) => ({
      ...currentValues,
      [fieldName]: value,
    }))
  }

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    authMutation.mutate()
  }

  const errorMessage = getMutationErrorMessage(authMutation.error)
  const title = mode === 'login' ? '로그인' : '회원가입'
  const submitText = mode === 'login' ? '로그인' : '회원가입'

  return (
    <main className="auth-shell">
      <section className="auth-panel" aria-labelledby="auth-title">
        <Link className="brand-block auth-brand" to="/">
          <span className="brand-mark" aria-hidden="true">
            WI
          </span>
          <div>
            <p className="eyebrow">What If</p>
            <h1>그때살걸</h1>
          </div>
        </Link>

        <div className="segmented-control" role="tablist" aria-label="auth mode">
          <button
            aria-selected={mode === 'login'}
            onClick={() => handleModeChange('login')}
            role="tab"
            type="button"
          >
            로그인
          </button>
          <button
            aria-selected={mode === 'signup'}
            onClick={() => handleModeChange('signup')}
            role="tab"
            type="button"
          >
            회원가입
          </button>
        </div>

        <form className="form-stack" onSubmit={handleSubmit}>
          <div className="form-heading">
            <h2 id="auth-title">{title}</h2>
            <p className="muted-text">BTC 과거 시장 구간으로 바로 진입합니다.</p>
          </div>

          <label className="field-label">
            아이디
            <input
              autoComplete="username"
              name="username"
              onChange={handleInputChange}
              required
              type="text"
              value={formValues.username}
            />
          </label>

          {mode === 'signup' ? (
            <label className="field-label">
              닉네임
              <input
                autoComplete="nickname"
                maxLength={50}
                name="nickname"
                onChange={handleInputChange}
                required
                type="text"
                value={formValues.nickname}
              />
            </label>
          ) : null}

          <label className="field-label">
            비밀번호
            <input
              autoComplete={mode === 'login' ? 'current-password' : 'new-password'}
              minLength={mode === 'signup' ? 8 : undefined}
              name="password"
              onChange={handleInputChange}
              required
              type="password"
              value={formValues.password}
            />
          </label>

          {errorMessage !== null ? <p className="error-message">{errorMessage}</p> : null}

          <button className="primary-action" disabled={authMutation.isPending} type="submit">
            {authMutation.isPending ? '처리 중' : submitText}
          </button>
        </form>
      </section>
    </main>
  )
}

function getRedirectPath(state: unknown): string {
  if (typeof state !== 'object' || state === null || !('from' in state)) {
    return '/simulation'
  }

  const { from } = state as { from?: unknown }
  return typeof from === 'string' ? from : '/simulation'
}

function getMutationErrorMessage(error: Error | null): string | null {
  if (error === null) {
    return null
  }

  if (error instanceof ApiError) {
    return error.message
  }

  return '요청을 처리하지 못했습니다.'
}
