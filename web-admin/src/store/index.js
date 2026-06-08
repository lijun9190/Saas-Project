import Vue from 'vue'
import Vuex from 'vuex'
import { safeParseLocalStorage, isValidStoredUser, isValidStringArray, isValidButtonPermissions, isValidCommercialEntitlements } from '../utils/localStorage'

Vue.use(Vuex)

export default new Vuex.Store({
  state: {
    user: safeParseLocalStorage('saas_user', null, isValidStoredUser),
    tenantPermissions: safeParseLocalStorage('saas_tenant_permissions', [], isValidStringArray),
    tenantButtonPermissions: safeParseLocalStorage('saas_tenant_button_permissions', null, isValidButtonPermissions),
    tenantCommercialEntitlements: safeParseLocalStorage('saas_tenant_commercial_entitlements', null, isValidCommercialEntitlements),
    tenant: {
      name: '星河科技',
      plan: '免费版',
      members: 3,
      customerUsage: 18,
      customerLimit: 20
    }
  },
  mutations: {
    // 保存登录用户信息，用于控制租户后台和平台后台菜单。
    setUser(state, user) {
      state.user = user
      window.localStorage.setItem('saas_user', JSON.stringify(user))
    },
    // 清理登录状态，用户退出或 token 失效时回到登录页。
    clearUser(state) {
      state.user = null
      state.tenantPermissions = []
      state.tenantButtonPermissions = null
      state.tenantCommercialEntitlements = null
      window.localStorage.removeItem('saas_user')
      window.localStorage.removeItem('saas_token')
      window.localStorage.removeItem('saas_tenant_permissions')
      window.localStorage.removeItem('saas_tenant_button_permissions')
      window.localStorage.removeItem('saas_tenant_commercial_entitlements')
    },
    // 保存服务端返回的租户权限编码，前端菜单和按钮只做体验层过滤。
    setTenantPermissions(state, permissions) {
      state.tenantPermissions = Array.isArray(permissions) ? permissions : []
      window.localStorage.setItem('saas_tenant_permissions', JSON.stringify(state.tenantPermissions))
    },
    // 保存服务端推导的按钮权限分组，null 表示权限摘要暂不可用，页面会保留原按钮入口。
    setTenantButtonPermissions(state, buttonPermissions) {
      state.tenantButtonPermissions = buttonPermissions == null ? null : buttonPermissions
      window.localStorage.setItem('saas_tenant_button_permissions', JSON.stringify(state.tenantButtonPermissions))
    },
    // 保存服务端返回的正式商用功能权益摘要，用于菜单和按钮体验层过滤。
    setTenantCommercialEntitlements(state, commercialEntitlements) {
      state.tenantCommercialEntitlements = commercialEntitlements == null ? null : commercialEntitlements
      window.localStorage.setItem('saas_tenant_commercial_entitlements', JSON.stringify(state.tenantCommercialEntitlements))
    },
    // 更新租户套餐摘要，用于套餐变更后刷新全局展示。
    setTenantPlan(state, planName) {
      state.tenant.plan = planName
    }
  }
})
