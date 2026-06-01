import Vue from 'vue'
import Router from 'vue-router'
import Login from '../views/Login.vue'
import Dashboard from '../views/Dashboard.vue'
import TenantSettings from '../views/TenantSettings.vue'
import TenantMembers from '../views/TenantMembers.vue'
import TenantLeads from '../views/TenantLeads.vue'
import TenantLeadForms from '../views/TenantLeadForms.vue'
import TenantCustomers from '../views/TenantCustomers.vue'
import SalesWorkbench from '../views/SalesWorkbench.vue'
import TenantPriorityCustomers from '../views/TenantPriorityCustomers.vue'
import TenantOpportunities from '../views/TenantOpportunities.vue'
import TenantProducts from '../views/TenantProducts.vue'
import TenantAutomationRules from '../views/TenantAutomationRules.vue'
import TenantApprovalCenter from '../views/TenantApprovalCenter.vue'
import TenantCustomerSuccess from '../views/TenantCustomerSuccess.vue'
import TenantCrmConfiguration from '../views/TenantCrmConfiguration.vue'
import TenantNotifications from '../views/TenantNotifications.vue'
import TenantReports from '../views/TenantReports.vue'
import TenantRevenueReports from '../views/TenantRevenueReports.vue'
import TenantTeamReports from '../views/TenantTeamReports.vue'
import BillingCenter from '../views/BillingCenter.vue'
import TenantBillingOrderPayment from '../views/TenantBillingOrderPayment.vue'
import PlatformDashboard from '../views/PlatformDashboard.vue'
import PlatformTenants from '../views/PlatformTenants.vue'
import PlatformUsers from '../views/PlatformUsers.vue'
import PlatformOrders from '../views/PlatformOrders.vue'
import PlatformPlans from '../views/PlatformPlans.vue'
import PlatformRolePermissions from '../views/PlatformRolePermissions.vue'
import PlatformPermissions from '../views/PlatformPermissions.vue'
import PlatformAuditLogs from '../views/PlatformAuditLogs.vue'
import PlatformLoginLogs from '../views/PlatformLoginLogs.vue'
import PlatformSubscriptionExpiries from '../views/PlatformSubscriptionExpiries.vue'
import PlatformTenantSuccess from '../views/PlatformTenantSuccess.vue'

Vue.use(Router)

const router = new Router({
  routes: [
    { path: '/', redirect: '/tenant/dashboard' },
    { path: '/login', component: Login },
    { path: '/tenant/dashboard', component: Dashboard, meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/settings', component: TenantSettings, meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/members', component: TenantMembers, meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/sales-workbench', component: SalesWorkbench, meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/priority-customers', component: TenantPriorityCustomers, meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/opportunities', component: TenantOpportunities, meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/products', component: TenantProducts, meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/automation-rules', component: TenantAutomationRules, meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/approvals', component: TenantApprovalCenter, meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/customer-success', component: TenantCustomerSuccess, meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/configuration', component: TenantCrmConfiguration, meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/notifications', component: TenantNotifications, meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/reports', component: TenantReports, meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/reports/revenue', component: TenantRevenueReports, meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/reports/team', component: TenantTeamReports, meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/leads', component: TenantLeads, meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/lead-forms', component: TenantLeadForms, meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/crm/customers', component: TenantCustomers, meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/billing', component: BillingCenter, meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/tenant/billing/orders/:orderNo', name: 'TenantBillingOrderPayment', component: TenantBillingOrderPayment, meta: { requiresAuth: true, space: 'tenant' } },
    { path: '/platform/dashboard', component: PlatformDashboard, meta: { requiresAuth: true, space: 'platform' } },
    { path: '/platform/tenants', component: PlatformTenants, meta: { requiresAuth: true, space: 'platform' } },
    { path: '/platform/subscription-expiries', component: PlatformSubscriptionExpiries, meta: { requiresAuth: true, space: 'platform' } },
    { path: '/platform/customer-success', component: PlatformTenantSuccess, meta: { requiresAuth: true, space: 'platform' } },
    { path: '/platform/users', component: PlatformUsers, meta: { requiresAuth: true, space: 'platform' } },
    { path: '/platform/rbac/roles', component: PlatformRolePermissions, meta: { requiresAuth: true, space: 'platform' } },
    { path: '/platform/rbac/permissions', component: PlatformPermissions, meta: { requiresAuth: true, space: 'platform' } },
    { path: '/platform/orders', component: PlatformOrders, meta: { requiresAuth: true, space: 'platform' } },
    { path: '/platform/plans', component: PlatformPlans, meta: { requiresAuth: true, space: 'platform' } },
    { path: '/platform/audit-logs', component: PlatformAuditLogs, meta: { requiresAuth: true, space: 'platform' } },
    { path: '/platform/login-logs', component: PlatformLoginLogs, meta: { requiresAuth: true, space: 'platform' } }
  ]
})

// 路由守卫负责登录态校验和双后台空间隔离。
router.beforeEach((to, from, next) => {
  const token = window.localStorage.getItem('saas_token')
  const user = JSON.parse(window.localStorage.getItem('saas_user') || 'null')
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
