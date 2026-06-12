import Vue from 'vue'
import Router from 'vue-router'
import { safeParseLocalStorage, isValidStoredUser } from '../utils/localStorage'
import { fetchCurrentUser } from '../api/auth'
import store from '../store'

Vue.use(Router)

// 页面级组件使用动态 import，减少后台首屏一次性加载的业务页面代码。
const view = name => () => import(`../views/${name}.vue`)

const router = new Router({
  routes: [
    { path: '/', redirect: '/tenant/dashboard' },
    { path: '/login', component: view('Login') },
    { path: '/tenant/dashboard', component: view('Dashboard'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/settings', component: view('TenantSettings'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/members', component: view('TenantMembers'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/sales-workbench', component: view('SalesWorkbench'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/priority-customers', component: view('TenantPriorityCustomers'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/report-center', component: view('TenantReportCenter'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/business-goals', component: view('TenantBusinessGoals'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/forecast-commit', component: view('TenantForecastCommit'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/opportunities', component: view('TenantOpportunities'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/products', component: view('TenantProducts'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/automation-rules', component: view('TenantAutomationRules'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/approvals', component: view('TenantApprovalCenter'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/customer-success', component: view('TenantCustomerSuccess'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/configuration', component: view('TenantCrmConfiguration'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/business-config', component: view('TenantBusinessConfig'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/sales-content', component: view('TenantSalesContent'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/assignment-config', component: view('TenantAssignmentConfig'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/import-center', component: view('TenantImportCenter'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/data-quality', component: view('TenantDataQualityWorkbench'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/pilot-feedback', component: view('TenantPilotFeedback'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/notifications', component: view('TenantNotifications'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/reports', component: view('TenantReports'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/reports/revenue', component: view('TenantRevenueReports'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/reports/team', component: view('TenantTeamReports'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/campaigns', component: view('TenantCampaigns'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/leads', component: view('TenantLeads'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/lead-forms', component: view('TenantLeadForms'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/customers', component: view('TenantCustomers'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/billing', component: view('BillingCenter'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/billing/orders/:orderNo', name: 'TenantBillingOrderPayment', component: view('TenantBillingOrderPayment'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/platform/dashboard', component: view('PlatformDashboard'), meta: { requiresAuth: true, space: 'platform' } },
    { path: '/platform/tenants', component: view('PlatformTenants'), meta: { requiresAuth: true, space: 'platform' } },
    { path: '/platform/tenant-delivery', component: view('PlatformTenantDeliveryWorkbench'), meta: { requiresAuth: true, space: 'platform' } },
    { path: '/platform/pilot-release', component: view('PlatformPilotReleaseWorkbench'), meta: { requiresAuth: true, space: 'platform' } },
    { path: '/platform/pilot-feedback', component: view('PlatformPilotFeedback'), meta: { requiresAuth: true, space: 'platform' } },
    { path: '/platform/pilot-acceptance', component: view('PlatformPilotAcceptanceDashboard'), meta: { requiresAuth: true, space: 'platform' } },
    { path: '/platform/security-ops', component: view('PlatformSecurityOps'), meta: { requiresAuth: true, space: 'platform' } },
    { path: '/platform/subscription-expiries', component: view('PlatformSubscriptionExpiries'), meta: { requiresAuth: true, space: 'platform' } },
    { path: '/platform/commercial-subscriptions', component: view('PlatformCommercialSubscriptions'), meta: { requiresAuth: true, space: 'platform' } },
    { path: '/platform/commercial-billing', component: view('PlatformCommercialBilling'), meta: { requiresAuth: true, space: 'platform' } },
    { path: '/platform/customer-success', component: view('PlatformTenantSuccess'), meta: { requiresAuth: true, space: 'platform' } },
    { path: '/platform/users', component: view('PlatformUsers'), meta: { requiresAuth: true, space: 'platform' } },
    { path: '/platform/rbac/roles', component: view('PlatformRolePermissions'), meta: { requiresAuth: true, space: 'platform' } },
    { path: '/platform/rbac/permissions', component: view('PlatformPermissions'), meta: { requiresAuth: true, space: 'platform' } },
    { path: '/platform/orders', component: view('PlatformOrders'), meta: { requiresAuth: true, space: 'platform' } },
    { path: '/platform/plans', component: view('PlatformPlans'), meta: { requiresAuth: true, space: 'platform' } },
    { path: '/platform/audit-logs', component: view('PlatformAuditLogs'), meta: { requiresAuth: true, space: 'platform' } },
    { path: '/platform/login-logs', component: view('PlatformLoginLogs'), meta: { requiresAuth: true, space: 'platform' } }
  ]
})

// 路由守卫负责登录态校验和双后台空间隔离。
router.beforeEach(async (to, from, next) => {
  let user = safeParseLocalStorage('saas_user', null, isValidStoredUser)
  if (to.meta.requiresAuth && !user) {
    user = await restoreCurrentUser()
    if (!user) {
      clearAuthSession()
      next('/login')
      return
    }
  }
  if (to.meta.space === 'platform' && user && user.userType !== 'platform') {
    next('/tenant/dashboard')
    return
  }
  if (to.path === '/login' && user) {
    next(user.userType === 'platform' ? '/platform/dashboard' : '/tenant/dashboard')
    return
  }
  next()
})

// 受保护路由在用户缓存缺失时，先用 HttpOnly Cookie 从服务端恢复身份，避免空间隔离判断被跳过。
async function restoreCurrentUser() {
  try {
    const response = await fetchCurrentUser()
    const user = response && response.data && response.data.data
    if (!isValidStoredUser(user)) {
      return null
    }
    store.commit('setUser', user)
    return user
  } catch (error) {
    return null
  }
}

// 身份恢复失败时清理所有本地身份摘要，认证 Cookie 由服务端过期或登出接口清理。
function clearAuthSession() {
  removeStoredItem('saas_user')
  removeStoredItem('saas_tenant_permissions')
  removeStoredItem('saas_tenant_button_permissions')
  removeStoredItem('saas_tenant_commercial_entitlements')
}

// 只删除仍存在的缓存项，避免坏缓存已被解析工具清理后重复触发删除副作用。
function removeStoredItem(key) {
  if (window.localStorage.getItem(key) !== null) {
    window.localStorage.removeItem(key)
  }
}

export default router
