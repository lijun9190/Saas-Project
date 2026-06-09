const BUTTON_PERMISSION_FALLBACKS = {
  'member.invite': ['member.manage'],
  'member.status': ['member.manage'],
  'member.role': ['member.manage'],
  'crm.lead.create': ['crm.lead.manage', 'crm.manage'],
  'crm.lead.convert': ['crm.lead.manage', 'crm.manage'],
  'crm.lead.assign': ['crm.assignment.manage', 'crm.manage'],
  'crm.customer.create': ['crm.customer.manage', 'crm.manage'],
  'crm.customer.update': ['crm.customer.manage', 'crm.manage'],
  'crm.customer.delete': ['crm.customer.manage', 'crm.manage'],
  'crm.customer.export': ['customer.export'],
  'crm.customer.transfer': ['crm.customer.transfer', 'crm.manage'],
  'crm.attachment.delete': ['crm.attachment.delete', 'crm.manage'],
  'crm.contract.amount.edit': ['crm.contract.amount.edit', 'crm.manage'],
  'crm.contract.void': ['crm.contract.void', 'crm.manage'],
  'crm.approval.approve': ['crm.approval.approve', 'crm.manage'],
  'crm.metrics.amount.view': ['crm.metrics.amount.view', 'crm.manage'],
  'crm.contact.manage': ['crm.customer.manage', 'crm.manage'],
  'crm.contact.import': ['crm.customer.manage', 'crm.manage'],
  'crm.import.upload': ['crm.import.manage', 'crm.manage'],
  'crm.data.import': ['crm.customer.manage', 'crm.manage'],
  'crm.contact.export': ['customer.export'],
  'crm.opportunity.create': ['crm.opportunity.manage', 'crm.manage'],
  'crm.opportunity.stage': ['crm.opportunity.manage', 'crm.manage']
}

const BUTTON_ENTITLEMENT_REQUIREMENTS = {
  'crm.customer.export': 'report.export',
  'crm.contact.export': 'report.export',
  'crm.metrics.amount.view': 'report.export',
  'crm.import.upload': 'data.import',
  'crm.contact.import': 'data.import',
  'crm.data.import': 'data.import',
  'crm.attachment.delete': 'files.enabled',
  'crm.approval.approve': 'approval.enabled'
}

// 根据按钮编码推断服务端按钮权限分组，保持和 /api/tenant/permissions/me 返回结构一致。
function buttonGroup(buttonCode) {
  if (!buttonCode || buttonCode.indexOf('.') < 0) {
    return ''
  }
  return buttonCode.split('.')[0]
}

// 在旧权限摘要缺少 buttonPermissions 字段时，用既有权限编码做迁移期兼容推导。
function isCoveredByFallbackPermission(buttonCode, permissions) {
  if (!Array.isArray(permissions) || permissions.length === 0) {
    return false
  }
  const fallbackPermissions = BUTTON_PERMISSION_FALLBACKS[buttonCode] || []
  return fallbackPermissions.some(permission => permissions.indexOf(permission) >= 0)
}

// 判断商业功能权益是否允许展示该按钮；权益摘要缺失时保留入口，由后端兜底拦截。
function isCoveredByCommercialEntitlement(buttonCode, commercialEntitlements) {
  const featureCode = BUTTON_ENTITLEMENT_REQUIREMENTS[buttonCode]
  if (!featureCode || commercialEntitlements == null) {
    return true
  }
  if (Array.isArray(commercialEntitlements.enabledFeatureCodes)) {
    return commercialEntitlements.enabledFeatureCodes.indexOf(featureCode) >= 0
  }
  const feature = commercialEntitlements.features && commercialEntitlements.features[featureCode]
  if (feature && Object.prototype.hasOwnProperty.call(feature, 'enabled')) {
    return feature.enabled === true
  }
  return false
}

// 判断当前页面是否展示指定按钮；前端只做体验层过滤，最终权限仍以后端接口校验为准。
function canUseButton(buttonPermissions, buttonCode, permissions, commercialEntitlements) {
  if (!buttonCode) {
    return false
  }
  let allowedByPermission = false
  if (buttonPermissions == null) {
    if (Array.isArray(permissions) && permissions.length === 0) {
      allowedByPermission = true
    } else {
      allowedByPermission = Array.isArray(permissions) ? isCoveredByFallbackPermission(buttonCode, permissions) : true
    }
  } else if (Array.isArray(buttonPermissions)) {
    allowedByPermission = buttonPermissions.indexOf(buttonCode) >= 0
  } else {
    const group = buttonGroup(buttonCode)
    const groupButtons = buttonPermissions[group]
    if (Array.isArray(groupButtons)) {
      allowedByPermission = groupButtons.indexOf(buttonCode) >= 0
    }
  }
  return allowedByPermission && isCoveredByCommercialEntitlement(buttonCode, commercialEntitlements)
}

module.exports = {
  canUseButton,
  isCoveredByCommercialEntitlement
}
