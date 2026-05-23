<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">CRM 经营分析</p>
        <h1>经营报表</h1>
      </div>
      <div class="page-actions">
        <el-button icon="el-icon-back" @click="openReportsHome">返回报表中心</el-button>
        <el-button icon="el-icon-refresh" :loading="loading" @click="loadReports">刷新</el-button>
      </div>
    </div>

    <div v-loading="loading" class="reports-body">
      <el-alert
        v-if="featureLocked"
        class="reports-alert"
        title="当前套餐未开通销售工作台，暂无法查看 CRM 经营报表。"
        type="warning"
        :closable="false"
        show-icon
      />

      <div v-else class="reports-grid">
        <el-card shadow="never" class="report-card">
          <div slot="header" class="report-card-head">
            <strong>销售漏斗</strong>
            <span>按商机阶段统计数量和金额，工作台只保留行动入口。</span>
          </div>
          <div class="funnel-list">
            <div v-for="stage in summary.stageStats || []" :key="stage.stage" class="funnel-row">
              <div>
                <strong>{{ stage.stageName }}</strong>
                <span>{{ stage.count }} 个商机</span>
              </div>
              <em>{{ formatMoney(stage.amountCent) }}</em>
            </div>
          </div>
        </el-card>

        <el-card shadow="never" class="report-card">
          <div slot="header" class="report-card-head">
            <strong>预计收入摘要</strong>
            <span>按本月预计成交、阶段加权和逾期预计成交评估收入质量。</span>
          </div>
          <div class="expected-revenue-grid">
            <div>
              <span>本月预计</span>
              <strong>{{ formatMoney((summary.expectedRevenue || {}).monthExpectedAmountCent) }}</strong>
              <em>{{ (summary.expectedRevenue || {}).monthExpectedCount || 0 }} 个商机</em>
            </div>
            <div>
              <span>阶段加权</span>
              <strong>{{ formatMoney((summary.expectedRevenue || {}).weightedExpectedAmountCent) }}</strong>
              <em>按阶段概率粗算</em>
            </div>
            <div>
              <span>逾期预计</span>
              <strong>{{ formatMoney((summary.expectedRevenue || {}).overdueExpectedAmountCent) }}</strong>
              <em>{{ (summary.expectedRevenue || {}).overdueExpectedCount || 0 }} 个逾期</em>
            </div>
          </div>
        </el-card>

        <el-card shadow="never" class="report-card">
          <div slot="header" class="report-card-head">
            <strong>目标达成</strong>
            <span>展示当前可见范围内的本月目标、赢单和缺口。</span>
          </div>
          <div class="goal-grid">
            <div>
              <span>月度目标</span>
              <strong>{{ formatMoney((summary.salesGoal || {}).monthlyGoalAmountCent) }}</strong>
            </div>
            <div>
              <span>达成率</span>
              <strong>{{ formatRate((summary.salesGoal || {}).attainmentRate) }}</strong>
            </div>
            <div>
              <span>目标缺口</span>
              <strong>{{ formatMoney((summary.salesGoal || {}).gapAmountCent) }}</strong>
            </div>
            <div>
              <span>目标状态</span>
              <strong>{{ goalStatusText((summary.salesGoal || {}).goalStatus) }}</strong>
            </div>
            <div>
              <span>低于目标成员</span>
              <strong>{{ (summary.targetWarningSummary || {}).behindCount || 0 }}</strong>
            </div>
            <div>
              <span>未配置目标</span>
              <strong>{{ (summary.targetWarningSummary || {}).unconfiguredCount || 0 }}</strong>
            </div>
          </div>
        </el-card>

        <el-card shadow="never" class="report-card">
          <div slot="header" class="report-card-head">
            <strong>风险摘要</strong>
            <span>汇总沉默客户、资料缺口、逾期预计成交和高评分客户。</span>
          </div>
          <div class="goal-grid">
            <div>
              <span>风险等级</span>
              <strong>{{ riskLevelText((summary.crmRiskSummary || {}).riskLevel) }}</strong>
            </div>
            <div>
              <span>无联系人客户</span>
              <strong>{{ (summary.crmRiskSummary || {}).noContactCustomerCount || 0 }}</strong>
            </div>
            <div>
              <span>逾期预计商机</span>
              <strong>{{ (summary.crmRiskSummary || {}).overdueExpectedOpportunityCount || 0 }}</strong>
            </div>
            <div>
              <span>高评分客户</span>
              <strong>{{ (summary.crmRiskSummary || {}).highScoreCustomerCount || 0 }}</strong>
            </div>
          </div>
        </el-card>

        <el-card shadow="never" class="report-card">
          <div slot="header" class="report-card-head">
            <strong>最近 7 天销售趋势</strong>
            <span>按新增线索、完成跟进和新增客户观察过程动作。</span>
          </div>
          <el-table :data="summary.salesTrend || []" size="small" empty-text="暂无趋势数据">
            <el-table-column prop="date" label="日期" min-width="110" />
            <el-table-column prop="newLeadCount" label="线索" width="90" />
            <el-table-column prop="completedFollowCount" label="跟进" width="90" />
            <el-table-column prop="newCustomerCount" label="客户" width="90" />
          </el-table>
        </el-card>

        <el-card shadow="never" class="report-card">
          <div slot="header" class="report-card-head">
            <strong>预计收入趋势</strong>
            <span>按未来 7 天预计成交日期汇总推进中商机。</span>
          </div>
          <el-table :data="summary.expectedRevenueTrend || []" size="small" empty-text="暂无预计收入趋势">
            <el-table-column prop="date" label="日期" min-width="110" />
            <el-table-column label="预计金额" min-width="120">
              <template slot-scope="{ row }">{{ formatMoney(row.amountCent) }}</template>
            </el-table-column>
            <el-table-column prop="count" label="商机数" width="90" />
          </el-table>
        </el-card>
      </div>
    </div>
  </section>
</template>

<script>
import { fetchTenantSalesWorkbench } from '../api/tenant'

export default {
  name: 'TenantRevenueReports',
  data() {
    return {
      loading: false,
      featureLocked: false,
      summary: {}
    }
  },
  created() {
    this.loadReports()
  },
  methods: {
    // 加载经营报表数据，租户范围和负责人可见范围由后端工作台接口控制。
    async loadReports() {
      this.loading = true
      this.featureLocked = false
      try {
        const response = await fetchTenantSalesWorkbench()
        this.summary = response.data.data || {}
      } catch (error) {
        this.featureLocked = true
        this.summary = {}
      } finally {
        this.loading = false
      }
    },
    // 返回报表中心入口页，避免经营报表继续承担导航职责。
    openReportsHome() {
      this.$router.push({
        path: '/tenant/crm/reports'
      })
    },
    formatMoney(amountCent) {
      const amount = Number(amountCent || 0) / 100
      return `${amount.toLocaleString('zh-CN', { minimumFractionDigits: 0, maximumFractionDigits: 0 })} 元`
    },
    formatRate(value) {
      return `${Number(value || 0)}%`
    },
    goalStatusText(value) {
      const labels = {
        achieved: '已达成',
        near: '接近达成',
        behind: '低于目标',
        notConfigured: '未配置目标'
      }
      return labels[value] || '未配置目标'
    },
    riskLevelText(value) {
      const labels = {
        high: '高',
        medium: '中',
        low: '低'
      }
      return labels[value] || '低'
    }
  }
}
</script>

<style scoped>
.reports-body {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.reports-alert {
  margin-bottom: 2px;
}

.reports-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: 18px;
}

.report-card {
  border: 1px solid #e5e7eb;
}

.report-card-head {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.report-card-head span,
.funnel-row span,
.expected-revenue-grid span,
.expected-revenue-grid em,
.goal-grid span {
  color: #64748b;
  font-size: 13px;
  font-style: normal;
}

.funnel-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.funnel-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 0;
  border-bottom: 1px solid #edf2f7;
}

.funnel-row:last-child {
  border-bottom: none;
}

.funnel-row div {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.funnel-row em {
  color: #111827;
  font-style: normal;
  font-weight: 600;
}

.expected-revenue-grid,
.goal-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.expected-revenue-grid {
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.expected-revenue-grid div,
.goal-grid div {
  padding: 12px;
  background: #f8fafc;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
}

.expected-revenue-grid span,
.expected-revenue-grid em,
.goal-grid span {
  display: block;
  font-size: 12px;
}

.expected-revenue-grid strong,
.goal-grid strong {
  display: block;
  margin: 6px 0;
  color: #111827;
  font-size: 18px;
}

@media (max-width: 960px) {
  .reports-grid,
  .expected-revenue-grid,
  .goal-grid {
    grid-template-columns: 1fr;
  }
}
</style>
