<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">企业工作台</p>
        <h1>{{ tenant.name }}</h1>
      </div>
      <el-button type="primary">邀请成员</el-button>
    </div>

    <div class="metric-grid">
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
import { fetchTenantCurrent } from '../api/tenant'

export default {
  name: 'Dashboard',
  data() {
    return {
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
    // 加载当前租户摘要，用于工作台展示套餐和使用量。
    async loadTenant() {
      const response = await fetchTenantCurrent()
      const data = response.data.data
      this.tenant = {
        name: data.name,
        plan: data.planName,
        members: data.memberCount,
        customerUsage: data.customerUsage,
        customerLimit: data.customerLimit
      }
    }
  }
}
</script>
