<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">企业工作台</p>
        <h1>{{ tenant.name }}</h1>
      </div>
      <el-button type="primary">邀请成员</el-button>
    </div>

    <el-alert
      v-if="featureLocked"
      class="feature-alert"
      title="当前套餐未开通数据看板"
      type="warning"
      :closable="false"
      show-icon
    />

    <div class="metric-grid" v-loading="loading">
      <div class="metric">
        <span>当前套餐</span>
        <strong>{{ tenant.plan }}</strong>
      </div>
      <div class="metric">
        <span>成员数</span>
        <strong>{{ tenant.members }}</strong>
      </div>
      <div class="metric">
        <span>客户容量</span>
        <strong>{{ tenant.customerUsage }} / {{ tenant.customerLimit }}</strong>
      </div>
    </div>
  </section>
</template>

<script>
import { fetchTenantDashboard } from '../api/tenant'

export default {
  name: 'Dashboard',
  data() {
    return {
      loading: false,
      featureLocked: false,
      tenant: {
        name: '-',
        plan: '-',
        members: 0,
        customerUsage: 0,
        customerLimit: 0
      }
    }
  },
  async created() {
    await this.loadTenant()
  },
  methods: {
    // 加载当前租户看板摘要，用于工作台展示套餐和使用量，未开通看板时展示升级提示。
    async loadTenant() {
      this.loading = true
      this.featureLocked = false
      try {
        const response = await fetchTenantDashboard()
        const data = response.data.data
        this.tenant = {
          name: data.name,
          plan: data.planName,
          members: data.memberCount,
          customerUsage: data.customerUsage,
          customerLimit: data.customerLimit
        }
      } catch (error) {
        const message = error.response && error.response.data && error.response.data.message
        if (message === '当前套餐未开通该功能') {
          this.featureLocked = true
        } else if (message === '企业已停用，请联系平台运营') {
          return
        } else {
          this.$message.error(message || '工作台加载失败')
        }
      } finally {
        this.loading = false
      }
    }
  }
}
</script>

<style scoped>
.feature-alert {
  margin-bottom: 16px;
}
</style>
