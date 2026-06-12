<template>
  <section class="login-page">
    <div class="login-panel">
      <p class="eyebrow">团队型 CRM SaaS</p>
      <h1>登录工作台</h1>
      <p class="login-hint">租户账号进入企业后台，平台账号进入 SaaS 厂商管理后台。</p>
      <el-alert
        v-if="$route.query.reason === 'tenant-inactive'"
        class="login-alert"
        title="企业已停用，请联系平台运营处理后再登录。"
        type="warning"
        :closable="false"
        show-icon
      />
      <el-form :model="form" label-position="top" @submit.native.prevent>
        <el-form-item label="邮箱">
          <el-input v-model="form.email" placeholder="请输入登录邮箱" />
        </el-form-item>
        <el-form-item label="密码">
          <el-input v-model="form.password" type="password" placeholder="请输入密码" show-password />
        </el-form-item>
        <el-button type="primary" :loading="loading" class="full-button" @click="submit">登录</el-button>
      </el-form>
      <div v-if="demoMode" class="demo-users">
        <button @click="useTenantFree">免费版租户</button>
        <button @click="useTenantBasic">基础版租户</button>
        <button @click="useTenantPro">专业版租户</button>
        <button @click="usePlatform">平台演示账号</button>
      </div>
    </div>
  </section>
</template>

<script>
import { login } from '../api/auth'
import { isDemoMode } from '../utils/runtimeMode'

export default {
  name: 'Login',
  data() {
    return {
      loading: false,
      demoMode: isDemoMode(),
      form: {
        email: '',
        password: ''
      }
    }
  },
  methods: {
    // 使用免费版演示租户账号，便于验证免费套餐容量和功能限制。
    useTenantFree() {
      this.useDemoAccount('tenant-free@example.com')
    },
    // 使用基础版演示租户账号，便于验证导出等基础套餐权益。
    useTenantBasic() {
      this.useDemoAccount('tenant-basic@example.com')
    },
    // 使用专业版演示租户账号，便于验证团队分析等高级套餐权益。
    useTenantPro() {
      this.useDemoAccount('tenant-pro@example.com')
    },
    // 使用平台演示账号，便于快速进入 SaaS 厂商管理后台。
    usePlatform() {
      this.useDemoAccount('platform-admin@example.com')
    },
    // 回填真实数据库种子账号，所有演示入口共享同一默认密码。
    useDemoAccount(email) {
      if (!this.demoMode) {
        return
      }
      this.form.email = email
      this.form.password = 'Demo@123456'
    },
    // 提交登录表单，保存 token 后按账号类型跳转到对应后台。
    async submit() {
      this.loading = true
      try {
        const response = await login(this.form)
        const data = response.data.data
        this.$store.commit('setUser', data)
        this.$router.replace(data.userType === 'platform' ? '/platform/dashboard' : '/tenant/dashboard')
      } catch (error) {
        const message = error.response && error.response.data && error.response.data.message
        this.$message.error(message || '登录失败，请检查账号和密码')
      } finally {
        this.loading = false
      }
    }
  }
}
</script>

<style scoped>
.login-alert {
  margin-bottom: 16px;
}
</style>
