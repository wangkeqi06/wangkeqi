import { defineStore } from 'pinia'
import { http, TOKEN_KEY } from '../api/http'

export interface UserInfo {
  id: number
  name: string
  mail: string
  headImg?: string
  slogan?: string
  role: number
  status?: number
  createTime?: string
}

export const useAuthStore = defineStore('auth', {
  state: () => ({
    token: localStorage.getItem(TOKEN_KEY) || '',
    user: null as UserInfo | null,
    loading: false
  }),
  getters: {
    isLoggedIn: (state) => Boolean(state.token),
    isAdmin: (state) => state.user?.role === 1,
    canOperate: (state) => state.user?.role === 1 || state.user?.role === 2
  },
  actions: {
    async login(mail: string, pwd: string) {
      const token = await http.post<string>('/user/v1/login', { mail, pwd }) as unknown as string
      this.token = token
      localStorage.setItem(TOKEN_KEY, token)
      await this.fetchInfo()
    },
    async fetchInfo() {
      if (!this.token) return null
      this.loading = true
      try {
        this.user = await http.get<UserInfo>('/user/v1/info') as unknown as UserInfo
        return this.user
      } catch {
        this.clear()
        return null
      } finally {
        this.loading = false
      }
    },
    async logout() {
      try {
        await http.post('/user/v1/logout')
      } finally {
        this.clear()
      }
    },
    clear() {
      this.token = ''
      this.user = null
      localStorage.removeItem(TOKEN_KEY)
    }
  }
})
