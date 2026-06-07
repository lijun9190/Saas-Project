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
  'crm.data.import': ['crm.customer.manage', 'crm.manage'],
  'crm.contact.export': ['customer.export'],
  'crm.opportunity.create': ['crm.opportunity.manage', 'crm.manage'],
  'crm.opportunity.stage': ['crm.opportunity.manage', 'crm.manage']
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

// 判断当前页面是否展示指定按钮；前端只做体验层过滤，最终权限仍以后端接口校验为准。
function canUseButton(buttonPermissions, buttonCode, permissions) {
  if (!buttonCode) {
    return false
  }
  if (buttonPermissions == null) {
    if (Array.isArray(permissions) && permissions.length === 0) {
      return true
    }
    return Array.isArray(permissions) ? isCoveredByFallbackPermission(buttonCode, permissions) : true
  }
  if (Array.isArray(buttonPermissions)) {
    return buttonPermissions.indexOf(buttonCode) >= 0
  }
  const group = buttonGroup(buttonCode)
  const groupButtons = buttonPermissions[group]
  if (Array.isArray(groupButtons)) {
    return groupButtons.indexOf(buttonCode) >= 0
  }
  return false
}

module.exports = {
  canUseButton
}
