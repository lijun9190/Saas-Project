<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">CRM 经营分析</p>
        <h1>经营报表</h1>
      </div>
      <div class="page-actions">
        <el-button icon="el-icon-back" @click="openReportsHome">返回报表中心</el-button>
        <el-button icon="el-icon-download" @click="exportReport">导出报表</el-button>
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
        <el-card shadow="never" class="report-card wide-card">
          <div class="report-card-head">
            <strong>统一筛选</strong>
            <span>{{ reportFilters.startDate || '-' }} 至 {{ reportFilters.endDate || '-' }}</span>
          </div>
        </el-card>

        <el-card shadow="never" class="report-card wide-card">
          <div slot="header" class="report-card-head">
            <strong>指标口径</strong>
            <span>导出内容会附带筛选条件、生成时间、操作者和脱敏说明。</span>
          </div>
          <ul class="metric-definition-list">
            <li v-for="item in metricDefinitions" :key="item">{{ item }}</li>
          </ul>
        </el-card>

        <el-card shadow="never" class="report-card">
          <div slot="header" class="report-card-head">
            <strong>销售漏斗</strong>
            <span>按商机阶段统计数量和金额，点击阶段进入漏斗钻取。</span>
          </div>
          <ReportChart
            type="funnel"
            :rows="funnelRows"
            label-key="stageName"
            value-key="count"
            meta-key="conversionRateText"
            @select="openStageOpportunities"
          />
        </el-card>

        <el-card shadow="never" class="report-card">
          <div slot="header" class="report-card-head">
            <strong>预计收入摘要</strong>
            <span>按本月预计成交、阶段加权和逾期预计成交评估收入质量。</span>
          </div>
          <div class="forecast-filter">
            <el-radio-group v-model="forecastRange" size="mini" @change="loadRevenueForecast">
              <el-radio-button label="month">本月</el-radio-button>
              <el-radio-button label="quarter">本季度</el-radio-button>
            </el-radio-group>
            <el-button size="mini" icon="el-icon-refresh" @click="loadRevenueForecast">刷新预测</el-button>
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
              <span>预测收入</span>
              <strong>{{ formatMoney(revenueForecast.forecastAmountCent) }}</strong>
              <em>{{ revenueForecast.openOpportunityCount || 0 }} 个开放商机</em>
            </div>
            <div>
              <span>已赢单</span>
              <strong>{{ formatMoney(revenueForecast.wonAmountCent) }}</strong>
              <em>{{ revenueForecast.wonOpportunityCount || 0 }} 个赢单</em>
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
            <span>销售趋势图表按新增线索、完成跟进和新增客户观察过程动作。</span>
          </div>
          <el-table :data="salesTrendReport.trendRows || summary.salesTrend || []" size="small" empty-text="暂无趋势数据">
            <el-table-column prop="date" label="日期" min-width="110" />
            <el-table-column prop="bucket" label="周期" min-width="110" />
            <el-table-column prop="newLeadCount" label="线索" width="90" />
            <el-table-column prop="completedFollowCount" label="跟进" width="90" />
            <el-table-column prop="newCustomerCount" label="客户" width="90" />
          </el-table>
          <ReportChart
            type="bar"
            :rows="salesTrendReport.trendRows || summary.salesTrend || []"
            label-key="bucket"
            value-key="newLeadCount"
          />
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
          <ReportChart
            type="line"
            :rows="summary.expectedRevenueTrend || []"
            label-key="date"
            value-key="amountCent"
          />
        </el-card>

        <el-card shadow="never" class="report-card wide-card">
          <div slot="header" class="report-card-head">
            <strong>来源转化报表</strong>
            <span>按线索来源统计客户、商机、赢单、线索转客率和赢单金额。</span>
          </div>
          <el-table :data="sourceConversionRows" size="small" empty-text="暂无来源转化数据">
            <el-table-column prop="source" label="来源" min-width="120" />
            <el-table-column prop="leadCount" label="线索" width="90" />
            <el-table-column prop="customerCount" label="客户" width="90" />
            <el-table-column label="线索转客率" width="110">
              <template slot-scope="{ row }">{{ formatRate(row.leadToCustomerConversionRatePercent) }}</template>
            </el-table-column>
            <el-table-column prop="opportunityCount" label="商机" width="90" />
            <el-table-column prop="wonOpportunityCount" label="赢单" width="90" />
            <el-table-column label="赢单金额" min-width="130">
              <template slot-scope="{ row }">{{ formatMoney(row.wonAmountCent) }}</template>
            </el-table-column>
            <el-table-column label="钻取" width="90">
              <template slot-scope="{ row }">
                <el-button type="text" size="mini" @click="openSourceLeads(row)">线索</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-card>

        <el-card shadow="never" class="report-card wide-card">
          <div slot="header" class="report-card-head">
            <strong>漏斗钻取</strong>
            <span>展示最近一次点击漏斗阶段后的商机明细和导出内容。</span>
          </div>
          <el-table :data="funnelDrillDown.opportunities || []" size="small" empty-text="请选择漏斗阶段">
            <el-table-column prop="name" label="商机" min-width="160" />
            <el-table-column prop="stage" label="阶段" width="120" />
            <el-table-column label="金额" min-width="120">
              <template slot-scope="{ row }">{{ formatMoney(row.amountCent) }}</template>
            </el-table-column>
          </el-table>
        </el-card>
      </div>
    </div>
  </section>
</template>

<script>
import ReportChart from '../components/ReportChart.vue'
import {
  fetchTenantFunnelStageDrillDown,
  fetchTenantReportFilters,
  fetchTenantRevenueForecast,
  fetchTenantSalesWorkbench,
  fetchTenantSalesTrendReport,
  fetchTenantSourceConversionReport,
  exportTenantReport
} from '../api/tenant'
const { downloadCsvFile } = require('../utils/csvDownload')

export default {
  name: 'TenantRevenueReports',
  components: {
    ReportChart
  },
  data() {
    return {
      loading: false,
      featureLocked: false,
      summary: {},
      forecastRange: 'month',
      revenueForecast: {},
      sourceConversionRows: [],
      reportFilters: {},
      salesTrendReport: {},
      funnelDrillDown: {}
    }
  },
  computed: {
    metricDefinitions() {
      return [
        '赢单金额=状态为 won 的商机金额汇总',
        '预测收入=开放商机金额按阶段赢率加权',
        '漏斗转化率=当前阶段数量除以上一阶段数量'
      ]
    },
    funnelRows() {
      return (this.summary.stageStats || []).map(stage => Object.assign({}, stage, {
        conversionRateText: `${Number(stage.conversionRate || 0)}% · ${this.formatMoney(stage.amountCent)} · ${Number(stage.winProbability || 0)}% 赢率`
      }))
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
        await Promise.all([
          this.loadReportFilters(),
          this.loadRevenueForecast(),
          this.loadSourceConversions(),
          this.loadSalesTrendReport()
        ])
      } catch (error) {
        this.featureLocked = true
        this.summary = {}
      } finally {
        this.loading = false
      }
    },
    // 加载统一筛选模型，经营报表所有图表和钻取共用该筛选口径。
    async loadReportFilters() {
      const response = await fetchTenantReportFilters({})
      this.reportFilters = response.data.data || {}
    },
    // 加载预计收入预测，赢单金额和开放商机预测在后端分开统计。
    async loadRevenueForecast() {
      const response = await fetchTenantRevenueForecast({
        rangeType: this.forecastRange
      })
      this.revenueForecast = response.data.data || {}
    },
    // 加载来源转化报表，来源钻取仍交给线索列表页承接。
    async loadSourceConversions() {
      const response = await fetchTenantSourceConversionReport()
      this.sourceConversionRows = response.data.data || []
    },
    // 加载销售趋势图表，支持后续切换日、周、月粒度。
    async loadSalesTrendReport() {
      const response = await fetchTenantSalesTrendReport({ granularity: 'day' })
      this.salesTrendReport = response.data.data || {}
    },
    // 返回报表中心入口页，避免经营报表继续承担导航职责。
    openReportsHome() {
      this.$router.push({
        path: '/tenant/crm/reports'
      })
    },
    // 点击漏斗阶段后进入商机列表，阶段筛选仍由商机页和后端数据权限共同兜底。
    openStageOpportunities(stage) {
      this.loadFunnelStageDrillDown(stage.stage)
      this.$router.push({
        path: '/tenant/crm/opportunities',
        query: {
          stage: stage.stage,
          status: 'open'
        }
      })
    },
    // 点击漏斗阶段后读取阶段商机明细，导出 CSV 内容由后端一并返回。
    async loadFunnelStageDrillDown(stage) {
      const response = await fetchTenantFunnelStageDrillDown(stage, {})
      this.funnelDrillDown = response.data.data || {}
    },
    // 导出经营报表，CSV 由后端写入口径和审计，前端只负责触发下载。
    async exportReport() {
      const response = await exportTenantReport('revenue', {
        filters: this.reportFilters,
        metricDefinitions: this.metricDefinitions
      })
      const result = response.data.data || {}
      downloadCsvFile(result.filename, result.content, 'revenue-report.csv')
    },
    // 点击来源后进入线索列表，source 参数由线索页按现有筛选能力处理。
    openSourceLeads(row) {
      this.$router.push({
        path: '/tenant/crm/leads',
        query: {
          source: row.source
        }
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

.wide-card {
  grid-column: 1 / -1;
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

.forecast-filter {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  margin-bottom: 12px;
}

.metric-definition-list {
  margin: 0;
  padding-left: 18px;
  color: #475569;
  line-height: 1.8;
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
