<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">CRM 经营分析</p>
        <h1>报表中心</h1>
      </div>
      <div class="page-actions">
        <el-button icon="el-icon-back" @click="openSalesWorkbench">返回工作台</el-button>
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

      <template v-else>
        <div class="report-metrics">
          <div>
            <span>本月目标</span>
            <strong>{{ formatMoney((summary.salesGoal || {}).monthlyGoalAmountCent) }}</strong>
          </div>
          <div>
            <span>本月赢单</span>
            <strong>{{ formatMoney((summary.salesGoal || {}).monthWonAmountCent) }}</strong>
          </div>
          <div>
            <span>推进中商机</span>
            <strong>{{ summary.openCount || 0 }}</strong>
          </div>
          <div>
            <span>预计收入</span>
            <strong>{{ formatMoney((summary.expectedRevenue || {}).monthExpectedAmountCent) }}</strong>
          </div>
        </div>

        <div class="report-entry-grid">
          <el-card shadow="never" class="report-entry-card">
            <div class="entry-content">
              <div>
                <strong>经营报表</strong>
                <span>查看销售漏斗、预计收入、目标达成、风险摘要和趋势。</span>
              </div>
              <el-button type="primary" icon="el-icon-data-line" @click="openRevenueReports">查看经营报表</el-button>
            </div>
          </el-card>

          <el-card shadow="never" class="report-entry-card">
            <div class="entry-content">
              <div>
                <strong>团队报表</strong>
                <span>查看成员目标、成员排行、专业版老板看板和输单原因。</span>
              </div>
              <el-button type="primary" icon="el-icon-s-custom" @click="openTeamReports">查看团队报表</el-button>
            </div>
          </el-card>
        </div>
      </template>
    </div>
  </section>
</template>

<script>
import { fetchTenantSalesWorkbench } from '../api/tenant'

export default {
  name: 'TenantReports',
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
    // 加载报表入口页摘要，只展示导航所需关键指标，详细表格进入独立报表页。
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
    // 返回销售工作台，减少报表页深层浏览后的迷路成本。
    openSalesWorkbench() {
      this.$router.push({
        path: '/tenant/crm/sales-workbench'
      })
    },
    // 进入经营报表页查看漏斗、收入和风险趋势。
    openRevenueReports() {
      this.$router.push({
        path: '/tenant/crm/reports/revenue'
      })
    },
    // 进入团队报表页查看成员目标和老板看板。
    openTeamReports() {
      this.$router.push({
        path: '/tenant/crm/reports/team'
      })
    },
    formatMoney(amountCent) {
      const amount = Number(amountCent || 0) / 100
      return `${amount.toLocaleString('zh-CN', { minimumFractionDigits: 0, maximumFractionDigits: 0 })} 元`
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

.report-metrics,
.report-entry-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
}

.report-entry-grid {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.report-metrics div {
  padding: 16px;
  background: #ffffff;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
}

.report-metrics span {
  display: block;
  color: #64748b;
  font-size: 12px;
}

.report-metrics strong {
  display: block;
  margin-top: 8px;
  color: #111827;
  font-size: 24px;
}

.report-entry-card {
  border: 1px solid #e5e7eb;
}

.entry-content {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18px;
}

.entry-content div {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.entry-content strong {
  color: #111827;
  font-size: 20px;
}

.entry-content span {
  color: #64748b;
  font-size: 13px;
  line-height: 1.5;
}

@media (max-width: 960px) {
  .report-metrics,
  .report-entry-grid {
    grid-template-columns: 1fr;
  }

  .entry-content {
    align-items: flex-start;
    flex-direction: column;
  }
}
</style>
