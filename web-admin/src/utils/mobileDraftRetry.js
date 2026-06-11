export const MOBILE_DRAFT_RETRY_STATUS = {
  permission: 'permission',
  conflict: 'conflict',
  validation: 'validation',
  network: 'network',
  service: 'service'
}

const PERMISSION_PATTERN = /(权限|无权|未授权|登录|401|403|forbidden|unauthorized)/i
const CONFLICT_PATTERN = /(冲突|已变更|已关闭|已删除|状态|409|conflict|closed|deleted|changed)/i
const VALIDATION_PATTERN = /(必填|不能为空|校验|格式|参数|400|validation|required|invalid)/i

// 将提交失败归类为移动端可处理状态，重试时仍由原服务端接口重新校验权限和对象状态。
export function classifyMobileDraftSubmitError(error) {
  const status = error && error.response ? error.response.status : null
  const message = extractErrorMessage(error)
  if (status === 401 || status === 403 || PERMISSION_PATTERN.test(message)) {
    return MOBILE_DRAFT_RETRY_STATUS.permission
  }
  if (status === 409 || CONFLICT_PATTERN.test(message)) {
    return MOBILE_DRAFT_RETRY_STATUS.conflict
  }
  if (status === 400 || status === 422 || VALIDATION_PATTERN.test(message)) {
    return MOBILE_DRAFT_RETRY_STATUS.validation
  }
  if (!error || !error.response) {
    return MOBILE_DRAFT_RETRY_STATUS.network
  }
  return MOBILE_DRAFT_RETRY_STATUS.service
}

// 构造页面可直接绑定的重试状态，统一保留原始错误摘要和发生时间。
export function buildMobileDraftRetryState(error, fallback = '提交失败，草稿已保留') {
  const status = classifyMobileDraftSubmitError(error)
  return {
    visible: true,
    status,
    message: buildMobileDraftRetryMessage(status, error, fallback),
    failedAt: new Date().toISOString()
  }
}

// 根据错误类型生成站内可处理提示，避免移动端只看到模糊的提交失败。
export function buildMobileDraftRetryMessage(status, error, fallback = '提交失败，草稿已保留') {
  const detail = extractErrorMessage(error)
  const suffix = detail && detail !== fallback ? `：${detail}` : ''
  if (status === MOBILE_DRAFT_RETRY_STATUS.permission) {
    return `权限或登录状态已变化，请重新确认权限后重试${suffix}`
  }
  if (status === MOBILE_DRAFT_RETRY_STATUS.conflict) {
    return `冲突提示：对象状态可能已变化，请刷新确认后再重试${suffix}`
  }
  if (status === MOBILE_DRAFT_RETRY_STATUS.validation) {
    return `必填或格式校验未通过，请补充表单后重试${suffix}`
  }
  if (status === MOBILE_DRAFT_RETRY_STATUS.network) {
    return `网络暂不可用，草稿已保留，可稍后重试${suffix}`
  }
  return `${fallback}${suffix}`
}

// 提取后端错误信息，兼容 Axios 响应和普通异常对象。
function extractErrorMessage(error) {
  if (!error) {
    return ''
  }
  if (error.response && error.response.data && error.response.data.message) {
    return error.response.data.message
  }
  return error.message || ''
}
