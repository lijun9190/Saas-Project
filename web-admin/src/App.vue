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
      <button class="logout-button" @click="logout">退出登录</button>
    </aside>
    <main :class="isLoginPage ? 'login-workspace' : 'workspace'">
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
      <router-view />
    </main>
  </div>
</template>

<script>
import { logout as logoutRequest } from './api/auth'
import { fetchTenantGlobalSearch, fetchTenantPermissions } from './api/tenant'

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
    // 根据后台空间返回对应菜单，避免租户和平台入口混杂。
    menuItems() {
      if (this.$route.path.indexOf('/platform') === 0) {
        return [
          { path: '/platform/dashboard', label: '平台概览' },
          { path: '/platform/tenants', label: '租户管理' },
          { path: '/platform/subscription-expiries', label: '订阅到期' },
          { path: '/platform/customer-success', label: '客户成功' },
          { path: '/platform/users', label: '用户管理' },
          { path: '/platform/rbac/roles', label: '角色权限' },
          { path: '/platform/rbac/permissions', label: '权限字典' },
          { path: '/platform/orders', label: '订单管理' },
          { path: '/platform/plans', label: '套餐配置' },
          { path: '/platform/audit-logs', label: '审计日志' },
          { path: '/platform/login-logs', label: '登录日志' }
        ]
      }
      return [
        { path: '/tenant/dashboard', label: '企业工作台', permission: 'dashboard.view' },
        { path: '/tenant/settings', label: '企业设置', permission: 'tenant.profile.manage' },
        { path: '/tenant/members', label: '成员管理', permission: 'member.manage' },
        { path: '/tenant/crm/sales-workbench', label: '销售工作台', permission: 'crm.opportunity.manage' },
        { path: '/tenant/notifications', label: '通知中心', permission: 'dashboard.view' },
        { path: '/tenant/crm/opportunities', label: '商机管理', permission: 'crm.opportunity.manage' },
        { path: '/tenant/crm/products', label: '产品目录', permission: 'crm.opportunity.manage' },
        { path: '/tenant/crm/automation-rules', label: '自动化规则', permission: 'crm.opportunity.manage' },
        { path: '/tenant/crm/priority-customers', label: '重点客户', permission: 'crm.customer.manage' },
        { path: '/tenant/crm/reports', label: '报表中心', permission: 'crm.opportunity.manage' },
        { path: '/tenant/crm/leads', label: '线索管理', permission: 'crm.lead.manage' },
        { path: '/tenant/crm/lead-forms', label: '公开表单', permission: 'crm.lead.manage' },
        { path: '/tenant/crm/customers', label: '客户管理', permission: 'crm.customer.manage' },
        { path: '/tenant/billing', label: '套餐订阅', permission: 'billing.manage' }
      ].filter(item => this.hasTenantPermission(item.permission))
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
        this.$router.replace('/login')
      }
    }
  }
}
</script>

<style scoped>
.global-search-bar {
  position: sticky;
  top: 0;
  z-index: 20;
  max-width: 520px;
  margin: 0 0 16px auto;
  background: #ffffff;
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
</style>
