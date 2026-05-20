<template>
  <section v-loading="loading">
    <div class="page-head">
      <div>
        <p class="eyebrow">平台管理后台</p>
        <h1>SaaS 运营概览</h1>
      </div>
    </div>
    <div class="metric-grid">
      <div class="metric"><span>租户数</span><strong>{{ overview.tenantCount }}</strong></div>
      <div class="metric"><span>活跃租户</span><strong>{{ overview.activeTenantCount }}</strong></div>
      <div class="metric"><span>停用租户</span><strong>{{ overview.inactiveTenantCount }}</strong></div>
      <div class="metric"><span>活跃租户占比</span><strong>{{ overview.activeTenantRate }}%</strong></div>
      <div class="metric"><span>停用租户占比</span><strong>{{ overview.inactiveTenantRate }}%</strong></div>
      <div class="metric"><span>付费订单</span><strong>{{ overview.paidOrderCount }}</strong></div>
      <div class="metric"><span>待处理订单</span><strong>{{ overview.pendingOrderCount }}</strong></div>
      <div class="metric"><span>异常订单</span><strong>{{ overview.failedOrderCount }}</strong></div>
      <div class="metric"><span>已支付金额（分）</span><strong>{{ overview.paidAmountCent }}</strong></div>
      <div class="metric"><span>支付成功率</span><strong>{{ overview.paymentSuccessRate }}%</strong></div>
      <div class="metric"><span>异常订单率</span><strong>{{ overview.failedOrderRate }}%</strong></div>
      <div class="metric"><span>平均客单价（分）</span><strong>{{ overview.averagePaidOrderAmountCent }}</strong></div>
      <div class="metric"><span>最近 7 天付费租户</span><strong>{{ overview.recent7PaidTenantCount }}</strong></div>
      <div class="metric"><span>最近 7 天付费租户占比</span><strong>{{ overview.recent7PaidTenantRate }}%</strong></div>
      <div class="metric"><span>最近 7 天续费订单</span><strong>{{ overview.recent7RenewalOrderCount }}</strong></div>
      <div class="metric"><span>最近 7 天续费收入（分）</span><strong>{{ overview.recent7RenewalAmountCent }}</strong></div>
      <div class="metric"><span>最近 7 天续费租户</span><strong>{{ overview.recent7RenewalTenantCount }}</strong></div>
      <div class="metric"><span>最近 7 天续费订单占比</span><strong>{{ overview.recent7RenewalOrderRate }}%</strong></div>
      <div class="metric"><span>订阅到期提醒效果</span><strong>{{ overview.recent7ExpiryReminderRenewalRate }}%</strong></div>
      <div class="metric"><span>提醒次数</span><strong>{{ overview.recent7ExpiryReminderCount }}</strong></div>
      <div class="metric"><span>提醒租户</span><strong>{{ overview.recent7ExpiryReminderTenantCount }}</strong></div>
      <div class="metric"><span>提醒后续费订单</span><strong>{{ overview.recent7ExpiryReminderRenewalOrderCount }}</strong></div>
      <div class="metric"><span>提醒后续费收入（分）</span><strong>{{ overview.recent7ExpiryReminderRenewalAmountCent }}</strong></div>
      <div class="metric"><span>提醒后续费租户</span><strong>{{ overview.recent7ExpiryReminderRenewalTenantCount }}</strong></div>
      <div class="metric"><span>客户使用量</span><strong>{{ overview.customerUsage }}</strong></div>
      <div class="metric"><span>线索总数</span><strong>{{ overview.leadCount }}</strong></div>
    </div>
    <div class="section-panel">
      <div class="section-head">
        <h2>最近 7 天收入趋势</h2>
      </div>
      <el-table :data="overview.revenueTrend" size="small" border empty-text="暂无收入数据">
        <el-table-column prop="date" label="日期" min-width="120" />
        <el-table-column prop="amountCent" label="已支付金额（分）" min-width="150" />
        <el-table-column prop="paidOrderCount" label="付费订单数" min-width="120" />
      </el-table>
    </div>
    <div class="section-panel">
      <div class="section-head">
        <h2>渠道收入分布</h2>
      </div>
      <el-table :data="overview.revenueByChannel" size="small" border empty-text="暂无渠道收入数据">
        <el-table-column prop="channel" label="渠道" min-width="120" />
        <el-table-column prop="amountCent" label="已支付金额（分）" min-width="150" />
        <el-table-column prop="paidOrderCount" label="付费订单数" min-width="120" />
      </el-table>
    </div>
    <div class="section-panel">
      <div class="section-head">
        <h2>套餐收入分布</h2>
      </div>
      <el-table :data="overview.revenueByPlan" size="small" border empty-text="暂无套餐收入数据">
        <el-table-column prop="planCode" label="套餐编码" min-width="140" />
        <el-table-column prop="amountCent" label="已支付金额（分）" min-width="150" />
        <el-table-column prop="paidOrderCount" label="付费订单数" min-width="120" />
      </el-table>
    </div>
  </section>
</template>

<script>
import { fetchPlatformOverview } from '../api/platform'

export default {
  name: 'PlatformDashboard',
  data() {
    return {
      loading: false,
      overview: {
        tenantCount: 0,
        activeTenantCount: 0,
        inactiveTenantCount: 0,
        activeTenantRate: 0,
        inactiveTenantRate: 0,
        paidOrderCount: 0,
        pendingOrderCount: 0,
        failedOrderCount: 0,
        paidAmountCent: 0,
        paymentSuccessRate: 0,
        failedOrderRate: 0,
        averagePaidOrderAmountCent: 0,
        recent7PaidTenantCount: 0,
        recent7PaidTenantRate: 0,
        recent7RenewalOrderCount: 0,
        recent7RenewalAmountCent: 0,
        recent7RenewalTenantCount: 0,
        recent7RenewalOrderRate: 0,
        recent7ExpiryReminderCount: 0,
        recent7ExpiryReminderTenantCount: 0,
        recent7ExpiryReminderRenewalOrderCount: 0,
        recent7ExpiryReminderRenewalAmountCent: 0,
        recent7ExpiryReminderRenewalTenantCount: 0,
        recent7ExpiryReminderRenewalRate: 0,
        customerUsage: 0,
        leadCount: 0,
        revenueTrend: [],
        revenueByChannel: [],
        revenueByPlan: []
      }
    }
  },
  async created() {
    await this.loadOverview()
  },
  methods: {
    // 加载平台概览统计，避免首页关键指标写死。
    async loadOverview() {
      this.loading = true
      try {
        const response = await fetchPlatformOverview()
        this.overview = {
          ...this.overview,
          ...response.data.data,
          revenueTrend: response.data.data.revenueTrend || [],
          revenueByChannel: response.data.data.revenueByChannel || [],
          revenueByPlan: response.data.data.revenueByPlan || []
        }
      } finally {
        this.loading = false
      }
    }
  }
}
</script>
