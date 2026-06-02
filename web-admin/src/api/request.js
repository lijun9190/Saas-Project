import axios from 'axios'
import { Message } from 'element-ui'
import router from '../router'

const request = axios.create({
  baseURL: process.env.VUE_APP_API_BASE || 'http://localhost:8088',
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
      replaceLoginRoute('/login')
      // 登录过期由拦截器统一处理，返回挂起 Promise 避免业务页面 catch 再弹加载失败。
      return new Promise(() => {})
    }
    if (isInactiveTenantError(error)) {
      window.localStorage.removeItem('saas_token')
      window.localStorage.removeItem('saas_user')
      Message.error('企业已停用，请联系平台运营')
      replaceLoginRoute({ path: '/login', query: { reason: 'tenant-inactive' } })
    }
    return Promise.reject(error)
  }
)

// 登录态失效时只在目标地址不同才跳转，避免 Vue Router 抛出重复导航错误遮挡登录页。
function replaceLoginRoute(target) {
  if (isSameRoute(target)) {
    return
  }
  router.replace(target)
}

// 对比当前路由和目标登录路由，允许租户停用等场景通过 query 变化刷新登录页提示。
function isSameRoute(target) {
  const currentRoute = router.currentRoute || {}
  const targetPath = typeof target === 'string' ? target : target.path
  const targetQuery = typeof target === 'string' ? {} : (target.query || {})
  return currentRoute.path === targetPath && isSameQuery(currentRoute.query || {}, targetQuery)
}

// 路由 query 只关心键值是否一致，避免对象引用不同导致误判。
function isSameQuery(left, right) {
  const leftKeys = Object.keys(left).sort()
  const rightKeys = Object.keys(right).sort()
  if (leftKeys.length !== rightKeys.length) {
    return false
  }
  return leftKeys.every((key, index) => key === rightKeys[index] && String(left[key]) === String(right[key]))
}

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
