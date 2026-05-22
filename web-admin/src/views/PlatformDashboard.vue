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
      <div v-for="card in renewalMetricCards" :key="card.label" class="metric">
        <span>{{ card.label }}</span><strong>{{ card.value }}</strong>
      </div>
      <div class="metric"><span>客户使用量</span><strong>{{ overview.customerUsage }}</strong></div>
      <div class="metric"><span>线索总数</span><strong>{{ overview.leadCount }}</strong></div>
    </div>
    <div class="section-panel operation-checklist">
      <div class="section-head">
        <div>
          <h2>小范围付费试用运营检查</h2>
          <p>人工运营检查视图，用于集中查看待处理风险，不替代生产监控告警。</p>
        </div>
      </div>
      <div class="risk-grid">
        <div v-for="item in trialOperationChecklist.riskItems" :key="item.key" class="risk-item">
          <span>{{ item.label }}</span>
          <strong>{{ item.count || 0 }}</strong>
          <el-tag size="mini" :type="riskItemTagType(item.count)">
            {{ item.count > 0 ? '待处理' : '正常' }}
          </el-tag>
        </div>
      </div>
      <el-table
        :data="trialOperationChecklist.riskItems"
        size="small"
        border
        empty-text="暂无运营风险"
      >
        <el-table-column prop="label" label="风险项" min-width="180" />
        <el-table-column prop="count" label="数量" min-width="100" />
        <el-table-column label="运营状态" min-width="120">
          <template slot-scope="{ row }">
            <el-tag size="mini" :type="riskItemTagType(row.count)">
              {{ row.count > 0 ? '需要跟进' : '无需处理' }}
            </el-tag>
          </template>
        </el-table-column>
      </el-table>
    </div>
    <div class="section-panel reconciliation-panel">
      <div class="section-head">
        <div>
          <h2>支付回调对账异常</h2>
          <p>基于回调表状态扫描，展示异常回调明细；不等同于真实支付网关账单文件对账。</p>
        </div>
      </div>
      <div class="reconciliation-summary">
        <div class="metric"><span>异常回调</span><strong>{{ paymentReconciliation.issueCallbackCount }}</strong></div>
        <div class="metric"><span>匹配</span><strong>{{ paymentReconciliation.statusCounts.matched }}</strong></div>
        <div class="metric"><span>重复</span><strong>{{ paymentReconciliation.statusCounts.duplicate }}</strong></div>
        <div class="metric"><span>冲突</span><strong>{{ paymentReconciliation.statusCounts.conflict }}</strong></div>
        <div class="metric"><span>待核对</span><strong>{{ paymentReconciliation.statusCounts.pending }}</strong></div>
      </div>
      <el-table
        :data="paymentReconciliation.issueCallbacks"
        size="small"
        border
        empty-text="暂无对账异常"
      >
        <el-table-column prop="orderNo" label="订单号" min-width="150" />
        <el-table-column prop="channel" label="渠道" min-width="100" />
        <el-table-column label="对账状态" min-width="120">
          <template slot-scope="{ row }">
            <el-tag size="mini" :type="reconciliationStatusTagType(row.reconciliationStatus)">
              {{ reconciliationStatusLabel(row.reconciliationStatus) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="callbackStatus" label="回调状态" min-width="110" />
        <el-table-column prop="handledResult" label="处理结果" min-width="140" />
        <el-table-column prop="failureReason" label="失败原因" min-width="180" />
        <el-table-column prop="createdAt" label="创建时间" min-width="160" />
      </el-table>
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
import {
  fetchPlatformOverview,
  fetchPlatformPaymentReconciliationSummary,
  fetchPlatformTrialOperationChecklist
} from '../api/platform'
import { buildRenewalMetricCards } from '../utils/platformDashboardMetrics'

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
      },
      trialOperationChecklist: {
        failedPendingOrderCount: 0,
        issueCallbackCount: 0,
        pendingRefundReviewCount: 0,
        needsInfoRefundCount: 0,
        expiringSubscriptionCount: 0,
        expiredSubscriptionCount: 0,
        riskItems: [
          { key: 'failedPendingOrders', label: '待处理失败订单', count: 0 },
          { key: 'issueCallbacks', label: '异常支付回调', count: 0 },
          { key: 'pendingRefundReviews', label: '待审核退款', count: 0 },
          { key: 'needsInfoRefunds', label: '待补材料退款', count: 0 },
          { key: 'expiringSubscriptions', label: '7天内到期订阅', count: 0 },
          { key: 'expiredSubscriptions', label: '已过期付费订阅', count: 0 }
        ]
      },
      paymentReconciliation: {
        totalCallbackCount: 0,
        issueCallbackCount: 0,
        statusCounts: {
          matched: 0,
          duplicate: 0,
          conflict: 0,
          pending: 0
        },
        issueCallbacks: []
      }
    }
  },
  async created() {
    await this.loadOverview()
  },
  computed: {
    // 将续费和提醒后转化指标集中构造，避免空值在模板中被误展示为 undefined%。
    renewalMetricCards() {
      return buildRenewalMetricCards(this.overview)
    }
  },
  methods: {
    // 加载平台概览统计，避免首页关键指标写死。
    async loadOverview() {
      this.loading = true
      try {
        const [response, checklistResponse, reconciliationResponse] = await Promise.all([
          fetchPlatformOverview(),
          fetchPlatformTrialOperationChecklist(),
          fetchPlatformPaymentReconciliationSummary()
        ])
        this.overview = {
          ...this.overview,
          ...response.data.data,
          revenueTrend: response.data.data.revenueTrend || [],
          revenueByChannel: response.data.data.revenueByChannel || [],
          revenueByPlan: response.data.data.revenueByPlan || []
        }
        this.trialOperationChecklist = {
          ...this.trialOperationChecklist,
          ...checklistResponse.data.data,
          riskItems: checklistResponse.data.data.riskItems || this.trialOperationChecklist.riskItems
        }
        this.paymentReconciliation = {
          ...this.paymentReconciliation,
          ...reconciliationResponse.data.data,
          statusCounts: {
            ...this.paymentReconciliation.statusCounts,
            ...(reconciliationResponse.data.data.statusCounts || {})
          },
          issueCallbacks: reconciliationResponse.data.data.issueCallbacks || []
        }
      } finally {
        this.loading = false
      }
    },
    // 根据风险数量返回标签样式，帮助运营先处理有数量的风险项。
    riskItemTagType(count) {
      return count > 0 ? 'danger' : 'success'
    },
    // 将后端对账状态映射为平台运营可读文案。
    reconciliationStatusLabel(status) {
      if (status === 'matched') {
        return '匹配'
      }
      if (status === 'duplicate') {
        return '重复'
      }
      if (status === 'conflict') {
        return '冲突'
      }
      return '待核对'
    },
    // 根据对账状态返回标签样式，突出需要人工核对的冲突回调。
    reconciliationStatusTagType(status) {
      if (status === 'matched') {
        return 'success'
      }
      if (status === 'conflict') {
        return 'danger'
      }
      if (status === 'duplicate') {
        return 'warning'
      }
      return 'info'
    }
  }
}
</script>

<style scoped>
.section-head p {
  margin: 6px 0 0;
  color: #64748b;
  font-size: 13px;
}

.operation-checklist {
  border-color: #fecaca;
  background: #fffafa;
}

.reconciliation-panel {
  border-color: #bfdbfe;
  background: #f8fbff;
}

.risk-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(170px, 1fr));
  gap: 12px;
  margin-bottom: 16px;
}

.risk-item {
  display: grid;
  grid-template-columns: 1fr auto;
  align-items: center;
  gap: 8px;
  min-height: 78px;
  padding: 14px;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  background: #ffffff;
}

.risk-item span {
  color: #475569;
  font-size: 13px;
}

.risk-item strong {
  font-size: 24px;
  color: #111827;
}

.risk-item .el-tag {
  justify-self: start;
}

.reconciliation-summary {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: 12px;
  margin-bottom: 16px;
}
</style>
