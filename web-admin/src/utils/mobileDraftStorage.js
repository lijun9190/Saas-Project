export const MOBILE_DRAFT_STORAGE_KEY = 'saas-mobile-form-drafts'
export const MOBILE_DRAFT_TTL_MS = 7 * 24 * 60 * 60 * 1000
export const MOBILE_DRAFT_MAX_ENTRIES = 50
export const MOBILE_DRAFT_MAX_BYTES = 256 * 1024

const SENSITIVE_KEY_PATTERN = /(token|password|secret|credential|private[_-]?key|api[_-]?key|access[_-]?key|cert|certificate|connection[_-]?string|jdbc|dsn|storage)/i
const WINDOWS_PATH_PATTERN = /^[a-zA-Z]:\\/
const UNIX_PATH_PATTERN = /^\/(?:Users|home|var|tmp|etc)\//i

// 根据租户、用户、对象和来源页面生成草稿存储键，避免不同账号或表单互相覆盖。
export function buildMobileDraftKey({ tenantId, userId, objectType, objectId, sourcePage }) {
  if (!hasRealDraftIdentity({ tenantId, userId }) || !objectType || !sourcePage) {
    return ''
  }
  return [
    tenantId,
    userId,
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
  if (!key) {
    return null
  }
  const drafts = readDraftStore()
  drafts[key] = {
    scope: sanitizeDraftPayload(scope || {}),
    payload: sanitizeDraftPayload(payload || {}),
    savedAt: new Date().toISOString()
  }
  const limitedDrafts = enforceDraftCapacity(drafts)
  writeDraftStore(limitedDrafts)
  return limitedDrafts[key] || null
}

// 按作用域恢复移动端表单草稿，不存在或浏览器不支持本地存储时返回空值。
export function restoreMobileFormDraft(scope) {
  if (!canUseLocalStorage()) {
    return null
  }
  const key = buildMobileDraftKey(scope)
  if (!key) {
    return null
  }
  const drafts = readDraftStore()
  return drafts[key] || null
}

// 提交成功或用户放弃草稿后移除对应记录，其他表单草稿不受影响。
export function discardMobileFormDraft(scope) {
  if (!canUseLocalStorage()) {
    return
  }
  const key = buildMobileDraftKey(scope)
  if (!key) {
    return
  }
  const drafts = readDraftStore()
  if (Object.prototype.hasOwnProperty.call(drafts, key)) {
    delete drafts[key]
    writeDraftStore(drafts)
  }
}

// 清理指定租户和用户的全部草稿，退出或切换身份时不影响其他账号保留的记录。
export function clearMobileFormDraftsForIdentity(identity) {
  if (!canUseLocalStorage()) {
    return 0
  }
  const tenantId = normalizedIdentityValue(identity && identity.tenantId)
  const userId = normalizedIdentityValue(identity && identity.userId)
  if (!tenantId || !userId) {
    return 0
  }
  const drafts = readDraftStore()
  let removedCount = 0
  Object.keys(drafts).forEach(key => {
    const scope = drafts[key] && drafts[key].scope
    if (normalizedIdentityValue(scope && scope.tenantId) === tenantId &&
        normalizedIdentityValue(scope && scope.userId) === userId) {
      delete drafts[key]
      removedCount += 1
    }
  })
  if (removedCount > 0) {
    writeDraftStore(drafts)
  }
  return removedCount
}

// 从本地用户摘要中读取当前身份并清理草稿，供请求层会话失效路径复用。
export function clearMobileFormDraftsForStoredIdentity() {
  if (!canUseLocalStorage()) {
    return 0
  }
  try {
    const raw = window.localStorage.getItem('saas_user')
    const user = raw ? JSON.parse(raw) : null
    return clearMobileFormDraftsForIdentity({
      tenantId: user && user.tenantId,
      userId: user && (user.userId || user.id)
    })
  } catch (error) {
    return 0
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
    if (!parsed || Object.prototype.toString.call(parsed) !== '[object Object]') {
      window.localStorage.removeItem(MOBILE_DRAFT_STORAGE_KEY)
      return {}
    }
    const validDrafts = {}
    const now = Date.now()
    let changed = false
    Object.keys(parsed).forEach(key => {
      const draft = parsed[key]
      const savedAt = draft && Date.parse(draft.savedAt)
      if (!draft || Object.prototype.toString.call(draft) !== '[object Object]' ||
          !Number.isFinite(savedAt) || now - savedAt > MOBILE_DRAFT_TTL_MS) {
        changed = true
        return
      }
      validDrafts[key] = draft
    })
    const limitedDrafts = enforceDraftCapacity(validDrafts)
    if (Object.keys(limitedDrafts).length !== Object.keys(validDrafts).length) {
      changed = true
    }
    if (changed) {
      writeDraftStore(limitedDrafts)
    }
    return limitedDrafts
  } catch (error) {
    window.localStorage.removeItem(MOBILE_DRAFT_STORAGE_KEY)
    return {}
  }
}

// 按保存时间保留最新草稿，并同时限制记录数量和序列化体积。
function enforceDraftCapacity(drafts) {
  const entries = Object.keys(drafts).map(key => [key, drafts[key]])
    .sort((left, right) => Date.parse(right[1].savedAt) - Date.parse(left[1].savedAt))
    .slice(0, MOBILE_DRAFT_MAX_ENTRIES)
  const limitedDrafts = {}
  for (const [key, draft] of entries) {
    limitedDrafts[key] = draft
    if (draftStoreBytes(limitedDrafts) > MOBILE_DRAFT_MAX_BYTES) {
      delete limitedDrafts[key]
    }
  }
  return limitedDrafts
}

// 统一写入草稿命名空间，空集合删除主键以减少共享浏览器残留。
function writeDraftStore(drafts) {
  if (Object.keys(drafts).length === 0) {
    window.localStorage.removeItem(MOBILE_DRAFT_STORAGE_KEY)
    return
  }
  window.localStorage.setItem(MOBILE_DRAFT_STORAGE_KEY, JSON.stringify(drafts))
}

// 使用 UTF-8 字节数估算浏览器占用，避免中文内容绕过字符数量限制。
function draftStoreBytes(drafts) {
  const content = JSON.stringify(drafts)
  if (typeof TextEncoder !== 'undefined') {
    return new TextEncoder().encode(content).length
  }
  return unescape(encodeURIComponent(content)).length
}

// 将身份字段规范化为可比较字符串，空值不参与批量清理。
function normalizedIdentityValue(value) {
  return value === null || value === undefined || value === '' ? '' : String(value)
}

// 草稿只能绑定服务端登录态返回的正数租户和用户编号，禁止写入共享默认桶。
function hasRealDraftIdentity(identity) {
  const tenantId = Number(identity && identity.tenantId)
  const userId = Number(identity && identity.userId)
  return Number.isFinite(tenantId) && tenantId > 0 && Number.isFinite(userId) && userId > 0
}

// 判断当前运行环境是否允许访问浏览器本地存储，兼容测试和服务端渲染环境。
function canUseLocalStorage() {
  return typeof window !== 'undefined' && window.localStorage
}
