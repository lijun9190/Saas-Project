<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">平台管理后台</p>
        <h1>SaaS 运营概览</h1>
      </div>
    </div>
    <div class="metric-grid">
      <div class="metric"><span>租户数</span><strong>{{ overview.tenantCount }}</strong></div>
      <div class="metric"><span>付费订单</span><strong>{{ overview.paidOrderCount }}</strong></div>
      <div class="metric"><span>待处理订单</span><strong>{{ overview.pendingOrderCount }}</strong></div>
    </div>
  </section>
</template>

<script>
import { fetchPlatformOverview } from '../api/platform'

export default {
  name: 'PlatformDashboard',
  data() {
    return {
      overview: {
        tenantCount: 0,
        paidOrderCount: 0,
        pendingOrderCount: 0
      }
    }
  },
  async created() {
    await this.loadOverview()
  },
  methods: {
    // 加载平台概览统计，避免首页关键指标写死。
    async loadOverview() {
      const response = await fetchPlatformOverview()
      this.overview = response.data.data
    }
  }
}
</script>
