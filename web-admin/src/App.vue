<template>
  <div id="app" :class="isLoginPage ? 'login-shell' : 'app-shell'">
    <aside v-if="!isLoginPage" class="sidebar">
      <div class="brand">
        <span>CRM SaaS</span>
        <small>{{ spaceLabel }}</small>
      </div>
      <el-menu :default-active="$route.path" router background-color="#0f172a" text-color="#cbd5e1" active-text-color="#ffffff">
        <el-menu-item v-for="item in menuItems" :key="item.path" :index="item.path">{{ item.label }}</el-menu-item>
      </el-menu>
    </aside>
    <main :class="isLoginPage ? 'login-workspace' : 'workspace'">
      <div v-if="!isLoginPage" class="app-topbar">
        <div class="topbar-search">
          <div v-if="showTenantGlobalSearch" class="global-search-bar">
            <el-input
              v-model.trim="globalSearchKeyword"
              size="small"
              prefix-icon="el-icon-search"
              placeholder="搜索线索、客户、商机"
              @keyup.enter.native="loadGlobalSearch"
            >
              <el-button slot="append" :loading="globalSearchLoading" @click="loadGlobalSearch">搜索</el-button>
            </el-input>
            <div v-if="globalSearchResults.length" class="global-search-results">
              <button
                v-for="item in globalSearchResults"
                :key="`${item.type}-${item.id}`"
                type="button"
                @click="openGlobalSearchResult(item)"
              >
                <strong>{{ item.title }}</strong>
                <span>{{ globalSearchTypeText(item.type) }}</span>
              </button>
            </div>
          </div>
        </div>
        <div class="current-user">
          <div class="user-identity" tabindex="0">
            <div class="user-avatar">{{ userInitial }}</div>
            <div class="user-summary">
              <strong>{{ currentUserName }}</strong>
            </div>
          </div>
          <div class="user-popover">
            <div class="popover-avatar">{{ userInitial }}</div>
            <strong class="popover-name">{{ currentUserName }}</strong>
            <span class="popover-space">{{ spaceLabel }}</span>
            <button type="button" class="logout-button" @click="logout">退出登录</button>
          </div>
        </div>
      </div>
      <router-view />
    </main>
  </div>
</template>

<script>
import { logout as logoutRequest } from './api/auth'
import { fetchTenantGlobalSearch, fetchTenantPermissions } from './api/tenant'
import { handleNavigationPromise } from './utils/expectedErrors'

export default {
  name: 'App',
  data() {
    return {
      globalSearchKeyword: '',
      globalSearchLoading: false,
      globalSearchResults: []
    }
  },
  computed: {
    // 判断当前是否登录页，登录页不展示后台侧边栏。
    isLoginPage() {
      return this.$route.path === '/login'
    },
    // 根据当前路由判断后台空间名称。
    spaceLabel() {
      return this.$route.path.indexOf('/platform') === 0 ? '平台管理后台' : '租户后台'
    },
    // 只在租户后台展示 CRM 全局搜索，登录页和平台后台保持原布局。
    showTenantGlobalSearch() {
      return !this.isLoginPage && this.$route.path.indexOf('/tenant') === 0
    },
    // 当前用户展示信息只来自登录态缓存，不额外请求接口，避免顶部栏阻塞业务页面。
    currentUser() {
      return this.$store.state.user || {}
    },
    // 优先展示用户姓名，缺失时回退邮箱，保证演示账号也有可识别入口。
    currentUserName() {
      return this.currentUser.name || this.currentUser.email || '未登录用户'
    },
    // 用户头像取姓名或邮箱首字符，避免引入额外头像资源。
    userInitial() {
      return this.currentUserName.slice(0, 1).toUpperCase()
    },
    // 根据后台空间返回对应菜单，避免租户和平台入口混杂。
    menuItems() {
      if (this.$route.path.indexOf('/platform') === 0) {
        return [
          { path: '/platform/dashboard', label: '平台概览' },
          { path: '/platform/tenants', label: '租户管理' },
          { path: '/platform/tenant-delivery', label: '交付工作台' },
          { path: '/platform/pilot-release', label: '试点发布' },
          { path: '/platform/pilot-feedback', label: '试点反馈' },
          { path: '/platform/pilot-acceptance', label: '试点验收' },
          { path: '/platform/security-ops', label: '安全运维' },
          { path: '/platform/subscription-expiries', label: '订阅到期' },
          { path: '/platform/commercial-subscriptions', label: '订阅管理', permission: 'platform.tenant.manage' },
          { path: '/platform/commercial-billing', label: '商业运营', permission: 'platform.tenant.manage' },
          { path: '/platform/customer-success', label: '客户成功' },
          { path: '/platform/users', label: '用户管理' },
          { path: '/platform/rbac/roles', label: '角色权限' },
          { path: '/platform/rbac/permissions', label: '权限字典' },
          { path: '/platform/orders', label: '订单管理' },
          { path: '/platform/plans', label: '套餐配置', permission: 'platform.plan.manage' },
          { path: '/platform/audit-logs', label: '审计日志' },
          { path: '/platform/login-logs', label: '登录日志' }
        ].filter(item => this.hasPlatformPermission(item.permission))
      }
      return [
        { path: '/tenant/dashboard', label: '企业工作台', permission: 'dashboard.view' },
        { path: '/tenant/settings', label: '企业设置', permission: 'tenant.profile.manage' },
        { path: '/tenant/members', label: '成员管理', permission: 'member.manage' },
        { path: '/tenant/crm/sales-workbench', label: '销售工作台', permission: 'crm.opportunity.manage' },
        { path: '/tenant/notifications', label: '通知中心', permission: 'dashboard.view' },
        { path: '/tenant/crm/opportunities', label: '商机管理', permission: 'crm.opportunity.manage' },
        { path: '/tenant/crm/products', label: '产品目录', permission: 'crm.opportunity.manage' },
        { path: '/tenant/crm/automation-rules', label: '自动化规则', permission: 'crm.opportunity.manage', entitlement: 'automation.enabled' },
        { path: '/tenant/crm/approvals', label: '审批中心', permission: 'crm.opportunity.manage', entitlement: 'approval.enabled' },
        { path: '/tenant/crm/customer-success', label: '客户成功', permission: 'crm.customer.manage', entitlement: 'customer.success' },
        { path: '/tenant/crm/configuration', label: 'CRM 配置', permission: 'crm.settings.manage' },
        { path: '/tenant/crm/business-config', label: '配置中心', permission: 'crm.config.view' },
        { path: '/tenant/crm/sales-content', label: '销售内容', permission: 'crm.config.view' },
        { path: '/tenant/crm/assignment-config', label: '分配规则', permission: 'crm.assignment.manage' },
        { path: '/tenant/crm/import-center', label: '导入中心', permission: 'crm.import.manage', entitlement: 'data.import' },
        { path: '/tenant/crm/data-quality', label: '数据质量', permission: 'crm.customer.manage', entitlement: 'data.import' },
        { path: '/tenant/pilot-feedback', label: '试点反馈', permission: 'tenant.profile.manage' },
        { path: '/tenant/crm/priority-customers', label: '重点客户', permission: 'crm.customer.manage', entitlement: 'customer.success' },
        { path: '/tenant/crm/report-center', label: '报表中心', permission: 'crm.opportunity.manage', entitlement: 'report.export' },
        { path: '/tenant/crm/business-goals', label: '经营目标', permission: 'crm.opportunity.manage', entitlement: 'report.export' },
        { path: '/tenant/crm/forecast-commit', label: '预测提交', permission: 'crm.opportunity.manage', entitlement: 'report.export' },
        { path: '/tenant/crm/reports', label: '报表配置', permission: 'crm.opportunity.manage', entitlement: 'report.export' },
        { path: '/tenant/crm/campaigns', label: 'Campaign 管理', permission: 'crm.lead.manage' },
        { path: '/tenant/crm/leads', label: '线索管理', permission: 'crm.lead.manage' },
        { path: '/tenant/crm/lead-forms', label: '公开表单', permission: 'crm.lead.manage' },
        { path: '/tenant/crm/customers', label: '客户管理', permission: 'crm.customer.manage' },
        { path: '/tenant/billing', label: '套餐订阅', permission: 'billing.manage' }
      ].filter(item => this.hasTenantPermission(item.permission) && this.hasTenantCommercialEntitlement(item.entitlement))
    }
  },
  watch: {
    // 路由切换到租户后台时刷新权限，保证角色调整后菜单能尽快跟随服务端结果。
    '$route.path'() {
      this.loadTenantPermissions()
    }
  },
  created() {
    this.loadTenantPermissions()
  },
  methods: {
    // 判断前端是否展示租户菜单；空权限列表时保留菜单，避免接口短暂异常导致后台不可用。
    hasTenantPermission(permission) {
      const permissions = this.$store.state.tenantPermissions || []
      return permissions.length === 0 || permissions.indexOf(permission) >= 0 || this.isCoveredByLegacyCrmPermission(permission, permissions)
    },
    // 判断前端是否展示平台菜单；未返回平台权限摘要时保留菜单，最终仍以后端权限校验为准。
    hasPlatformPermission(permission) {
      if (!permission) {
        return true
      }
      const user = this.$store.state.user || {}
      const permissions = Array.isArray(user.platformPermissions)
        ? user.platformPermissions
        : (Array.isArray(user.permissions) ? user.permissions : [])
      return permissions.length === 0 || permissions.indexOf(permission) >= 0 || user.roleCode === 'platform_admin'
    },
    // 判断商业套餐是否允许展示租户菜单；权益摘要未加载时暂不隐藏，最终仍以后端校验为准。
    hasTenantCommercialEntitlement(entitlement) {
      if (!entitlement) {
        return true
      }
      const commercialEntitlements = this.$store.state.tenantCommercialEntitlements
      if (commercialEntitlements == null) {
        return true
      }
      if (Array.isArray(commercialEntitlements.enabledFeatureCodes)) {
        return commercialEntitlements.enabledFeatureCodes.indexOf(entitlement) >= 0
      }
      const feature = commercialEntitlements.features && commercialEntitlements.features[entitlement]
      return Boolean(feature && feature.enabled === true)
    },
    // 兼容旧版本只返回 crm.manage 的权限摘要，避免权限拆分后隐藏已有 CRM 菜单。
    isCoveredByLegacyCrmPermission(permission, permissions) {
      return permission && permission.indexOf('crm.') === 0 && permissions.indexOf('crm.manage') >= 0
    },
    // 从服务端读取当前租户权限摘要，前端只使用权限编码做体验层过滤。
    async loadTenantPermissions() {
      const user = this.$store.state.user
      if (this.isLoginPage || this.$route.path.indexOf('/tenant') !== 0 || !user || user.userType === 'platform') {
        return
      }
      try {
        const response = await fetchTenantPermissions()
        const data = response.data.data || {}
        this.$store.commit('setTenantPermissions', data.permissions || [])
        this.$store.commit('setTenantButtonPermissions', data.buttonPermissions)
        this.$store.commit('setTenantCommercialEntitlements', data.commercialEntitlements)
      } catch (error) {
        // 权限接口异常不能替代后端鉴权，保留当前菜单并由具体接口继续返回错误。
      }
    },
    // 执行租户全局搜索，结果由后端按当前登录人的数据范围收敛。
    async loadGlobalSearch() {
      if (!this.globalSearchKeyword) {
        this.globalSearchResults = []
        return
      }
      this.globalSearchLoading = true
      try {
        const response = await fetchTenantGlobalSearch({ keyword: this.globalSearchKeyword })
        const data = response.data.data || {}
        this.globalSearchResults = data.results || []
      } catch (error) {
        this.globalSearchResults = []
      } finally {
        this.globalSearchLoading = false
      }
    },
    // 打开搜索结果对应的 CRM 页面，并带上对象编号供页面后续定位。
    openGlobalSearchResult(item) {
      if (!item || !item.path) {
        return
      }
      this.globalSearchResults = []
      this.$router.push({
        path: item.path,
        query: {
          keyword: this.globalSearchKeyword,
          objectId: item.id,
          objectType: item.type
        }
      })
    },
    globalSearchTypeText(type) {
      const labels = {
        lead: '线索',
        customer: '客户',
        opportunity: '商机',
        contract: '合同',
        quote: '报价'
      }
      return labels[type] || 'CRM'
    },
    // 退出登录时先请求服务端写入审计，失败也继续清理本地凭证，避免用户卡在旧会话。
    async logout() {
      try {
        await logoutRequest()
      } catch (error) {
        // 退出接口失败不能阻断本地会话清理，后端认证仍会在后续请求中兜底拦截。
      } finally {
        this.$store.commit('clearUser')
        if (this.$route.path !== '/login') {
          // 避免当前已经在登录页时重复 replace，Vue Router 3 会将其作为 NavigationDuplicated 抛出。
          handleNavigationPromise(this.$router.replace('/login'), '退出登录跳转失败')
        }
      }
    }
  }
}
</script>

<style scoped>
.global-search-bar {
  position: relative;
  z-index: 20;
  width: min(100%, 520px);
  background: #ffffff;
}

.app-topbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  min-height: 48px;
  margin-bottom: 24px;
}

.topbar-search {
  flex: 1;
  min-width: 0;
}

.current-user {
  position: relative;
  min-width: 0;
  margin-left: auto;
  padding-bottom: 10px;
}

.user-identity {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
  padding: 7px 10px;
  background: rgba(255, 255, 255, 0.94);
  border: 1px solid #e2e8f0;
  border-radius: 999px;
  box-shadow: 0 8px 22px rgba(15, 23, 42, 0.08);
  cursor: default;
  transition: border-color 0.15s ease, box-shadow 0.15s ease, transform 0.15s ease;
}

.current-user:hover .user-identity,
.user-identity:focus {
  border-color: #bfdbfe;
  box-shadow: 0 10px 26px rgba(37, 99, 235, 0.14);
  outline: none;
  transform: translateY(-1px);
}

.user-avatar {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  flex: 0 0 34px;
  color: #ffffff;
  background: linear-gradient(135deg, #0f172a 0%, #2563eb 100%);
  border-radius: 50%;
  font-size: 14px;
  font-weight: 700;
  box-shadow: inset 0 0 0 1px rgba(255, 255, 255, 0.28);
}

.user-summary {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.user-summary strong {
  max-width: 120px;
  overflow: hidden;
  color: #111827;
  font-size: 14px;
  line-height: 18px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.user-popover {
  position: absolute;
  top: calc(100% + 2px);
  right: 0;
  z-index: 40;
  display: flex;
  flex-direction: column;
  align-items: center;
  width: 220px;
  padding: 22px 18px 16px;
  background: #ffffff;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  box-shadow: 0 18px 42px rgba(15, 23, 42, 0.16);
  opacity: 0;
  pointer-events: none;
  transform: translateY(8px);
  transition: opacity 0.16s ease, transform 0.16s ease, visibility 0.16s ease;
  visibility: hidden;
}

.current-user:hover .user-popover,
.current-user:focus-within .user-popover {
  opacity: 1;
  pointer-events: auto;
  transform: translateY(0);
  visibility: visible;
}

.popover-avatar {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 54px;
  height: 54px;
  color: #ffffff;
  background: linear-gradient(135deg, #0f172a 0%, #2563eb 100%);
  border: 3px solid #ffffff;
  border-radius: 50%;
  box-shadow: 0 8px 20px rgba(37, 99, 235, 0.2);
  font-size: 20px;
  font-weight: 700;
}

.popover-name {
  max-width: 100%;
  margin-top: 10px;
  overflow: hidden;
  color: #111827;
  font-size: 16px;
  line-height: 22px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.popover-space {
  margin-top: 4px;
  color: #64748b;
  font-size: 12px;
}

.logout-button {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 36px;
  margin-top: 16px;
  padding: 0 14px;
  color: #475569;
  background: #f8fafc;
  border: 1px solid #dbe4ee;
  border-radius: 6px;
  cursor: pointer;
  font-size: 13px;
  transition: color 0.15s ease, border-color 0.15s ease, background 0.15s ease, box-shadow 0.15s ease;
}

.logout-button:hover {
  color: #1d4ed8;
  background: #eff6ff;
  border-color: #93c5fd;
  box-shadow: 0 4px 12px rgba(37, 99, 235, 0.16);
}

.global-search-results {
  position: absolute;
  right: 0;
  left: 0;
  margin-top: 6px;
  padding: 6px;
  background: #ffffff;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
  box-shadow: 0 10px 24px rgba(15, 23, 42, 0.12);
}

.global-search-results button {
  display: flex;
  width: 100%;
  align-items: center;
  justify-content: space-between;
  padding: 8px 10px;
  background: transparent;
  border: 0;
  border-radius: 4px;
  color: #111827;
  cursor: pointer;
  text-align: left;
}

.global-search-results button:hover {
  background: #f8fafc;
}

.global-search-results span {
  color: #64748b;
  font-size: 12px;
}

@media (max-width: 900px) {
  .app-topbar {
    align-items: stretch;
    flex-direction: column;
  }

  .current-user {
    align-items: flex-end;
  }
}
</style>
