import Vue from 'vue'
import Router from 'vue-router'
import { safeParseLocalStorage, isValidStoredUser } from '../utils/localStorage'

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
    { path: '/tenant/crm/opportunities', component: view('TenantOpportunities'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/products', component: view('TenantProducts'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/automation-rules', component: view('TenantAutomationRules'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/approvals', component: view('TenantApprovalCenter'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/customer-success', component: view('TenantCustomerSuccess'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/configuration', component: view('TenantCrmConfiguration'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/business-config', component: view('TenantBusinessConfig'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/import-center', component: view('TenantImportCenter'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/pilot-feedback', component: view('TenantPilotFeedback'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/notifications', component: view('TenantNotifications'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/reports', component: view('TenantReports'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/reports/revenue', component: view('TenantRevenueReports'), meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/reports/team', component: view('TenantTeamReports'), meta: { requiresAuth: true, space: 'tenant' } },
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
router.beforeEach((to, from, next) => {
  const token = window.localStorage.getItem('saas_token')
  const user = safeParseLocalStorage('saas_user', null, isValidStoredUser)
  if (to.meta.requiresAuth && !token) {
    next('/login')
    return
  }
  if (to.meta.space === 'platform' && user && user.userType !== 'platform') {
    next('/tenant/dashboard')
    return
  }
  if (to.path === '/login' && token && user) {
    next(user.userType === 'platform' ? '/platform/dashboard' : '/tenant/dashboard')
    return
  }
  next()
})

export default router
