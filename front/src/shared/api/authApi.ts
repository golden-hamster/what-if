import { request } from './httpClient'

export interface SignupRequest {
  nickname: string
  password: string
  username: string
}

export interface LoginRequest {
  password: string
  username: string
}

export interface AuthResponse {
  accessToken: string
  nickname: string
  role: string
  userId: number
  username: string
}

export async function signup(requestBody: SignupRequest): Promise<AuthResponse> {
  const response = await request<AuthResponse>('/api/auth/signup', {
    auth: false,
    body: requestBody,
    method: 'POST',
  })

  return response.data
}

export async function login(requestBody: LoginRequest): Promise<AuthResponse> {
  const response = await request<AuthResponse>('/api/auth/login', {
    auth: false,
    body: requestBody,
    method: 'POST',
  })

  return response.data
}
