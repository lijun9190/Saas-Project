const PLAN_LIMIT_MESSAGE_MAP = {
  '线索容量已达套餐上限': '线索容量已达当前套餐上限，请升级套餐后继续新增线索。',
  '客户容量已达套餐上限': '客户容量已达当前套餐上限，请升级套餐后继续新增客户。',
  '本月导出次数已用完': '本月导出次数已用完，请升级套餐或下月再导出。',
  '当前套餐未开通高级报表': '当前套餐未开通高级报表，请升级到专业版后查看老板看板。',
  '自动化规则数量已达套餐上限': '自动化规则数量已达当前套餐上限，请升级套餐后继续创建规则。'
}

/**
 * 从后端异常响应中提取业务错误文案，前端只展示脱敏后的 message。
 */
export function extractApiErrorMessage(error) {
  return error && error.response && error.response.data && error.response.data.message
    ? error.response.data.message
    : ''
}

/**
 * 判断后端错误是否属于套餐容量或高级权益限制，便于页面展示升级提示。
 */
export function isPlanLimitMessage(message) {
  return Boolean(message && PLAN_LIMIT_MESSAGE_MAP[message])
}

/**
 * 将套餐限制错误转换成用户可理解的升级提示，其他业务错误保留后端中文文案。
 */
export function buildPlanLimitMessage(message, fallback) {
  if (isPlanLimitMessage(message)) {
    return PLAN_LIMIT_MESSAGE_MAP[message]
  }
  return message || fallback
}

/**
 * 直接从异常对象构建页面错误提示，避免各页面重复解析 ApiResponse。
 */
export function buildPlanLimitMessageFromError(error, fallback) {
  return buildPlanLimitMessage(extractApiErrorMessage(error), fallback)
}
