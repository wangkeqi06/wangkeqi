import axios from 'axios'

export const TOKEN_KEY = 'qilin_token'

export const http = axios.create({
  baseURL: '/api',
  timeout: 15_000,
  headers: { 'Content-Type': 'application/json' }
})

http.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_KEY)
  if (token) {
    config.headers.Authorization = token
  }
  return config
})

http.interceptors.response.use(
  (response) => {
    const body = response.data
    if (body && typeof body.code === 'number') {
      if (body.code === 200) return body.data
      const error = new Error(body.msg || '请求失败') as Error & { code?: number }
      error.code = body.code
      throw error
    }
    return body
  },
  (error) => {
    if (error.response?.status === 401 || [250006, 250008].includes(error.response?.data?.code)) {
      localStorage.removeItem(TOKEN_KEY)
    }
    return Promise.reject(error)
  }
)

export function errorMessage(error: unknown): string {
  if (axios.isAxiosError(error)) {
    return error.response?.data?.msg || error.message
  }
  return error instanceof Error ? error.message : '操作失败，请稍后再试'
}
