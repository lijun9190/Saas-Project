import request from './request'

// 登录接口，后端写入 HttpOnly 会话 Cookie，响应体只返回用户身份信息。
export function login(data) {
  return request.post('/api/auth/login', data)
}

// 退出登录接口，服务端失效 Cookie 会话，前端再清理可见身份缓存。
export function logout() {
  return request.post('/api/auth/logout')
}

// 查询当前登录用户，用于刷新页面后通过 Cookie 会话恢复身份。
export function fetchCurrentUser() {
  return request.get('/api/auth/me')
}
