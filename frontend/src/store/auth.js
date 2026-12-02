import { reactive, computed } from 'vue'
import { authApi } from '../api'

/** 轻量全局状态：课程项目规模下用 reactive 即可，无需引入 Pinia。 */
const state = reactive({
  token: localStorage.getItem('lab_token') || '',
  user: JSON.parse(localStorage.getItem('lab_user') || 'null')
})

export const authStore = {
  state,

  get isLoggedIn() {
    return !!state.token
  },

  get roles() {
    return state.user?.roles || []
  },

  get isAdmin() {
    return this.roles.includes('SYS_ADMIN') || this.roles.includes('LAB_ADMIN')
  },

  get isSysAdmin() {
    return this.roles.includes('SYS_ADMIN')
  },

  setSession(token, user) {
    state.token = token
    state.user = user
    localStorage.setItem('lab_token', token)
    localStorage.setItem('lab_user', JSON.stringify(user))
  },

  async login(form) {
    const data = await authApi.login(form)
    this.setSession(data.token, data.user)
    return data.user
  },

  async register(form) {
    return authApi.register(form)
  },

  async refresh() {
    const user = await authApi.me()
    state.user = user
    localStorage.setItem('lab_user', JSON.stringify(user))
    return user
  },

  async logout() {
    try {
      await authApi.logout()
    } catch (e) {
      // 令牌可能已过期，本地状态照常清理
    }
    state.token = ''
    state.user = null
    localStorage.removeItem('lab_token')
    localStorage.removeItem('lab_user')
  }
}

export const currentUser = computed(() => state.user)
