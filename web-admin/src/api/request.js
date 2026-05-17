import axios from 'axios'
import router from '../router'

const request = axios.create({
  baseURL: process.env.VUE_APP_API_BASE || 'http://localhost:8080',
  timeout: 10000
})

// 请求拦截器负责统一携带 JWT，后续登录完成后从本地安全存储读取。
request.interceptors.request.use(config => {
  const token = window.localStorage.getItem('saas_token')
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

// 响应拦截器负责处理登录过期，避免用户停留在无效会话页面。
request.interceptors.response.use(
  response => response,
  error => {
    if (error.response && error.response.status === 401) {
      window.localStorage.removeItem('saas_token')
      window.localStorage.removeItem('saas_user')
      router.replace('/login')
    }
    return Promise.reject(error)
  }
)

export default request
