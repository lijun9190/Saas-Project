// 格式化平台概览指标，后端暂未返回的空值统一显示为占位符。
export function formatPlatformMetricValue(value, suffix = '') {
  if (value === null || value === undefined || value === '') {
    return '-'
  }
  return suffix ? `${value}${suffix}` : value
}

// 构建续费与订阅到期提醒转化指标卡片，保持运营概览展示顺序稳定。
export function buildRenewalMetricCards(overview = {}) {
  return [
    { label: '最近 7 天续费订单', value: formatPlatformMetricValue(overview.recent7RenewalOrderCount) },
    { label: '最近 7 天续费收入（分）', value: formatPlatformMetricValue(overview.recent7RenewalAmountCent) },
    { label: '最近 7 天续费租户', value: formatPlatformMetricValue(overview.recent7RenewalTenantCount) },
    { label: '最近 7 天续费订单占比', value: formatPlatformMetricValue(overview.recent7RenewalOrderRate, '%') },
    { label: '提醒后续费转化率', value: formatPlatformMetricValue(overview.recent7ExpiryReminderRenewalRate, '%') },
    { label: '提醒次数', value: formatPlatformMetricValue(overview.recent7ExpiryReminderCount) },
    { label: '提醒租户', value: formatPlatformMetricValue(overview.recent7ExpiryReminderTenantCount) },
    { label: '提醒后续费订单', value: formatPlatformMetricValue(overview.recent7ExpiryReminderRenewalOrderCount) },
    { label: '提醒后续费收入（分）', value: formatPlatformMetricValue(overview.recent7ExpiryReminderRenewalAmountCent) },
    { label: '提醒后续费租户', value: formatPlatformMetricValue(overview.recent7ExpiryReminderRenewalTenantCount) }
  ]
}
