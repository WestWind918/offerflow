import { defineStore } from 'pinia'
import { ref } from 'vue'
import http from '../api/request'

export const useUserStore = defineStore('user', () => {
  const token = ref(localStorage.getItem('token') ?? '')
  const nickname = ref(localStorage.getItem('nickname') ?? '')

  async function login(form: { username: string; password: string }) {
    const data: any = await http.post('/auth/login', form)
    token.value = data.token
    nickname.value = data.nickname
    localStorage.setItem('token', data.token)
    localStorage.setItem('nickname', data.nickname)
  }

  async function register(form: {
    username: string
    password: string
    nickname?: string
    email?: string
  }) {
    const data: any = await http.post('/auth/register', form)
    token.value = data.token
    nickname.value = data.nickname
    localStorage.setItem('token', data.token)
    localStorage.setItem('nickname', data.nickname)
  }

  function logout() {
    token.value = ''
    nickname.value = ''
    localStorage.removeItem('token')
    localStorage.removeItem('nickname')
  }

  return { token, nickname, login, register, logout }
})
