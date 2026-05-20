import request from './request'

// 登录接口，返回 token 和用户身份信息。
export function login(data) {
  return request.post('/api/auth/login', data)
}

// 退出登录接口，服务端只记录审计，前端负责清理本地会话。
export function logout() {
  return request.post('/api/auth/logout')
}

// 查询当前登录用户，用于刷新页面后恢复身份。
export function fetchCurrentUser() {
  return request.get('/api/auth/me')
}
