// 安全解析本地 JSON 缓存，损坏或结构不符合预期时清理 key 并回退默认值。
export function safeParseLocalStorage(key, fallback, validator) {
  const raw = window.localStorage.getItem(key)
  if (raw == null) {
    return fallback
  }
  try {
    const parsed = JSON.parse(raw)
    if (typeof validator === 'function' && !validator(parsed)) {
      window.localStorage.removeItem(key)
      return fallback
    }
    return parsed
  } catch (error) {
    window.localStorage.removeItem(key)
    return fallback
  }
}

// 校验本地用户缓存，只接受包含后台空间类型的对象或空值。
export function isValidStoredUser(value) {
  return value === null || (isPlainObject(value) && typeof value.userType === 'string')
}

// 校验权限编码数组，避免对象或混合类型进入菜单过滤逻辑。
export function isValidStringArray(value) {
  return Array.isArray(value) && value.every(item => typeof item === 'string')
}

// 校验按钮权限摘要，兼容数组形态和按分组返回的对象形态。
export function isValidButtonPermissions(value) {
  if (value === null || isValidStringArray(value)) {
    return true
  }
  if (!isPlainObject(value)) {
    return false
  }
  return Object.keys(value).every(key => isValidStringArray(value[key]))
}

// 校验商业权益摘要，确保菜单和按钮过滤只消费可预测的对象结构。
export function isValidCommercialEntitlements(value) {
  if (value === null) {
    return true
  }
  if (!isPlainObject(value)) {
    return false
  }
  if (Object.prototype.hasOwnProperty.call(value, 'enabledFeatureCodes') &&
      !isValidStringArray(value.enabledFeatureCodes)) {
    return false
  }
  if (Object.prototype.hasOwnProperty.call(value, 'features') && !isPlainObject(value.features)) {
    return false
  }
  return true
}

// 判断普通对象，排除数组和 null，避免缓存结构误判。
function isPlainObject(value) {
  return Object.prototype.toString.call(value) === '[object Object]'
}
