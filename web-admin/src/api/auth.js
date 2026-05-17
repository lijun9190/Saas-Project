import request from './request'

// 登录接口，返回 token 和用户身份信息。
export function login(data) {
  return request.post('/api/auth/login', data)
}

// 查询当前登录用户，用于刷新页面后恢复身份。
export function fetchCurrentUser() {
  return request.get('/api/auth/me')
}
