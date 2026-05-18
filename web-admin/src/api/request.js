import axios from 'axios'
import { Message } from 'element-ui'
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
    if (isInactiveTenantError(error)) {
      window.localStorage.removeItem('saas_token')
      window.localStorage.removeItem('saas_user')
      Message.error('企业已停用，请联系平台运营')
      router.replace({ path: '/login', query: { reason: 'tenant-inactive' } })
    }
    return Promise.reject(error)
  }
)

// 识别租户后台旧 Token 被企业停用状态拦截的业务错误，统一清理会话并给出明确提示。
function isInactiveTenantError(error) {
  const response = error.response
  if (!response || response.status !== 400) {
    return false
  }
  const url = response.config && response.config.url
  const message = response.data && response.data.message
  return typeof url === 'string' && url.indexOf('/api/tenant/') === 0 && message === '企业已停用，请联系平台运营'
}

export default request
