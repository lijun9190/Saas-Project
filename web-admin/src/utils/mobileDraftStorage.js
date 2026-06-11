export const MOBILE_DRAFT_STORAGE_KEY = 'saas-mobile-form-drafts'

const SENSITIVE_KEY_PATTERN = /(token|password|secret|credential|private[_-]?key|api[_-]?key|access[_-]?key|cert|certificate|connection[_-]?string|jdbc|dsn|storage)/i
const WINDOWS_PATH_PATTERN = /^[a-zA-Z]:\\/
const UNIX_PATH_PATTERN = /^\/(?:Users|home|var|tmp|etc)\//i

// 根据租户、用户、对象和来源页面生成草稿存储键，避免不同账号或表单互相覆盖。
export function buildMobileDraftKey({ tenantId, userId, objectType, objectId, sourcePage }) {
  return [
    tenantId || 'tenant',
    userId || 'user',
    objectType || 'form',
    objectId || 'new',
    sourcePage || 'page'
  ].map(value => encodeURIComponent(String(value))).join(':')
}

// 保存移动端表单草稿，写入前会剔除敏感字段并记录保存时间。
export function saveMobileFormDraft(scope, payload) {
  if (!canUseLocalStorage()) {
    return null
  }
  const key = buildMobileDraftKey(scope)
  const drafts = readDraftStore()
  drafts[key] = {
    scope: sanitizeDraftPayload(scope || {}),
    payload: sanitizeDraftPayload(payload || {}),
    savedAt: new Date().toISOString()
  }
  window.localStorage.setItem(MOBILE_DRAFT_STORAGE_KEY, JSON.stringify(drafts))
  return drafts[key]
}

// 按作用域恢复移动端表单草稿，不存在或浏览器不支持本地存储时返回空值。
export function restoreMobileFormDraft(scope) {
  if (!canUseLocalStorage()) {
    return null
  }
  const drafts = readDraftStore()
  return drafts[buildMobileDraftKey(scope)] || null
}

// 提交成功或用户放弃草稿后移除对应记录，其他表单草稿不受影响。
export function discardMobileFormDraft(scope) {
  if (!canUseLocalStorage()) {
    return
  }
  const key = buildMobileDraftKey(scope)
  const drafts = readDraftStore()
  if (Object.prototype.hasOwnProperty.call(drafts, key)) {
    delete drafts[key]
    window.localStorage.setItem(MOBILE_DRAFT_STORAGE_KEY, JSON.stringify(drafts))
  }
}

// 递归清理草稿载荷，避免把凭证字段或本机路径写入浏览器草稿。
export function sanitizeDraftPayload(value) {
  if (Array.isArray(value)) {
    return value.map(item => sanitizeDraftPayload(item))
  }
  if (value && Object.prototype.toString.call(value) === '[object Object]') {
    return Object.keys(value).reduce((result, key) => {
      if (!SENSITIVE_KEY_PATTERN.test(key)) {
        result[key] = sanitizeDraftPayload(value[key])
      }
      return result
    }, {})
  }
  if (typeof value === 'string' && (WINDOWS_PATH_PATTERN.test(value) || UNIX_PATH_PATTERN.test(value))) {
    return '[REDACTED_PATH]'
  }
  return value
}

// 读取草稿命名空间，JSON 损坏时主动清理，避免后续表单反复解析失败。
function readDraftStore() {
  try {
    const raw = window.localStorage.getItem(MOBILE_DRAFT_STORAGE_KEY)
    const parsed = raw ? JSON.parse(raw) : {}
    return parsed && Object.prototype.toString.call(parsed) === '[object Object]' ? parsed : {}
  } catch (error) {
    window.localStorage.removeItem(MOBILE_DRAFT_STORAGE_KEY)
    return {}
  }
}

// 判断当前运行环境是否允许访问浏览器本地存储，兼容测试和服务端渲染环境。
function canUseLocalStorage() {
  return typeof window !== 'undefined' && window.localStorage
}
