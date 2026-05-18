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
      <router-view />
    </main>
  </div>
</template>

<script>
export default {
  name: 'App',
  computed: {
    // 判断当前是否登录页，登录页不展示后台侧边栏。
    isLoginPage() {
      return this.$route.path === '/login'
    },
    // 根据当前路由判断后台空间名称。
    spaceLabel() {
      return this.$route.path.indexOf('/platform') === 0 ? '平台管理后台' : '租户后台'
    },
    // 根据后台空间返回对应菜单，避免租户和平台入口混杂。
    menuItems() {
      if (this.$route.path.indexOf('/platform') === 0) {
        return [
          { path: '/platform/dashboard', label: '平台概览' },
          { path: '/platform/tenants', label: '租户管理' },
          { path: '/platform/users', label: '用户管理' },
          { path: '/platform/orders', label: '订单管理' },
          { path: '/platform/plans', label: '套餐配置' },
          { path: '/platform/audit-logs', label: '审计日志' },
          { path: '/platform/login-logs', label: '登录日志' }
        ]
      }
      return [
        { path: '/tenant/dashboard', label: '企业工作台' },
        { path: '/tenant/settings', label: '企业设置' },
        { path: '/tenant/members', label: '成员管理' },
        { path: '/tenant/crm/leads', label: '线索管理' },
        { path: '/tenant/crm/customers', label: '客户管理' },
        { path: '/tenant/billing', label: '套餐订阅' }
      ]
    }
  },
  methods: {
    // 退出登录时清理本地凭证并回到登录页。
    logout() {
      this.$store.commit('clearUser')
      this.$router.replace('/login')
    }
  }
}
</script>
