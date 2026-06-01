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
        <el-card shadow="never" class="filter-card">
          <div class="filter-head">
            <strong>统一筛选</strong>
            <span>{{ normalizedReportFilterText }}</span>
          </div>
        </el-card>

        <el-row :gutter="16">
          <el-col :xs="24" :lg="12">
            <el-card shadow="never" class="data-quality-card">
              <div slot="header" class="entry-content">
                <div>
                  <strong>我的视图 / 共享视图</strong>
                  <span>保存筛选、图表、分组字段和排序。</span>
                </div>
              </div>
              <el-table :data="reportViews" size="small" border>
                <el-table-column prop="viewName" label="视图" min-width="140" />
                <el-table-column prop="chartType" label="图表" width="90" />
                <el-table-column prop="shared" label="共享" width="80" />
              </el-table>
            </el-card>
          </el-col>
          <el-col :xs="24" :lg="12">
            <el-card shadow="never" class="data-quality-card">
              <div slot="header" class="entry-content">
                <div>
                  <strong>自定义指标</strong>
                  <span>计数、金额求和、平均值和转化率指标。</span>
                </div>
              </div>
              <el-table :data="metricRows" size="small" border>
                <el-table-column prop="metricName" label="指标" min-width="140" />
                <el-table-column prop="objectType" label="对象" width="90" />
                <el-table-column prop="calcType" label="计算" width="110" />
              </el-table>
            </el-card>
          </el-col>
        </el-row>

        <el-row :gutter="16">
          <el-col :xs="24" :lg="12">
            <el-card shadow="never" class="data-quality-card">
              <div slot="header" class="entry-content">
                <div>
                  <strong>交叉分析表</strong>
                  <span>按两个维度生成矩阵、合计行列，并支持 CSV 导出。</span>
                </div>
                <el-button icon="el-icon-download" @click="exportPivotCsv">CSV 导出</el-button>
              </div>
              <el-table :data="pivotRows" size="small" border>
                <el-table-column prop="row" label="行维度" min-width="120" />
                <el-table-column prop="column" label="列维度" min-width="120" />
                <el-table-column prop="value" label="数量" width="90" />
              </el-table>
            </el-card>
          </el-col>
          <el-col :xs="24" :lg="12">
            <el-card shadow="never" class="data-quality-card">
              <div slot="header" class="entry-content">
                <div>
                  <strong>目标偏差</strong>
                  <span>对比目标、实际、预测和缺口。</span>
                </div>
                <el-button icon="el-icon-camera" @click="createSnapshot">报表快照</el-button>
              </div>
              <el-table :data="goalVarianceRows" size="small" border>
                <el-table-column prop="dimensionValue" label="维度" min-width="100" />
                <el-table-column prop="targetAmountCent" label="目标" width="110" :formatter="moneyColumn" />
                <el-table-column prop="actualAmountCent" label="实际" width="110" :formatter="moneyColumn" />
                <el-table-column prop="gapAmountCent" label="缺口" width="110" :formatter="moneyColumn" />
              </el-table>
            </el-card>
          </el-col>
        </el-row>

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

        <el-card shadow="never" class="data-quality-card">
          <div slot="header" class="entry-content">
            <div>
              <strong>数据质量仪表盘</strong>
              <span>重复线索、重复客户、缺联系人、长期未跟进、无负责人和无下次跟进商机。</span>
            </div>
            <el-button type="primary" icon="el-icon-s-claim" @click="createDataQualityTasks">生成治理任务</el-button>
          </div>
          <div class="quality-grid">
            <button
              v-for="metric in dataQuality.metrics || []"
              :key="metric.code"
              type="button"
              @click="openQualityMetric(metric)"
            >
              <span>{{ metric.name }}</span>
              <strong>{{ metric.count || 0 }}</strong>
            </button>
          </div>
        </el-card>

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
import {
  createTenantDataQualityTasks,
  createTenantReportSnapshot,
  fetchTenantDataQualityDashboard,
  fetchTenantGoalVarianceReport,
  fetchTenantPivotReport,
  fetchTenantReportFilters,
  fetchTenantReportMetrics,
  fetchTenantReportViews,
  fetchTenantSalesWorkbench
} from '../api/tenant'

export default {
  name: 'TenantReports',
  data() {
    return {
      loading: false,
      featureLocked: false,
      summary: {},
      reportFilters: {},
      dataQuality: {},
      reportViews: [],
      metricRows: [],
      pivotRows: [],
      goalVarianceRows: []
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
        await Promise.all([
          this.loadReportFilters(),
          this.loadDataQualityDashboard(),
          this.loadReportViews(),
          this.loadReportMetrics(),
          this.loadPivotReport(),
          this.loadGoalVariance()
        ])
      } catch (error) {
        this.featureLocked = true
        this.summary = {}
      } finally {
        this.loading = false
      }
    },
    // 加载服务端统一筛选模型，报表中心入口页和明细报表共用同一筛选口径。
    async loadReportFilters() {
      const response = await fetchTenantReportFilters({})
      this.reportFilters = response.data.data || {}
    },
    // 加载数据质量仪表盘，点击指标后跳转到对应治理筛选结果。
    async loadDataQualityDashboard() {
      const response = await fetchTenantDataQualityDashboard()
      this.dataQuality = response.data.data || {}
    },
    // 加载我的视图和共享视图，报表中心入口只展示摘要列表。
    async loadReportViews() {
      const response = await fetchTenantReportViews()
      this.reportViews = response.data.data || []
    },
    // 加载自定义指标配置，实际计算由后续报表服务按白名单执行。
    async loadReportMetrics() {
      const response = await fetchTenantReportMetrics({})
      this.metricRows = response.data.data || []
    },
    // 加载默认交叉分析表，用客户来源和生命周期快速识别结构性差异。
    async loadPivotReport() {
      const response = await fetchTenantPivotReport({
        objectType: 'customer',
        rowDimension: 'source',
        columnDimension: 'lifecycleStage'
      })
      this.pivotRows = (response.data.data || {}).cells || []
    },
    // 加载成员目标偏差分析，用于快速发现目标、实际和预测缺口。
    async loadGoalVariance() {
      const response = await fetchTenantGoalVarianceReport({ dimension: 'member' })
      this.goalVarianceRows = (response.data.data || {}).rows || []
    },
    // 生成当前报表入口摘要快照，指标结果只记录站内汇总数据。
    async createSnapshot() {
      await createTenantReportSnapshot({
        snapshotName: '报表中心快照',
        reportType: 'sales',
        filterConfig: JSON.stringify(this.reportFilters || {}),
        metricResultJson: JSON.stringify({
          summary: this.summary,
          pivotRows: this.pivotRows,
          goalVarianceRows: this.goalVarianceRows
        })
      })
      this.$message.success('报表快照已生成')
    },
    // 导出当前交叉分析结果为 CSV 文本，前端只导出已展示的站内汇总。
    exportPivotCsv() {
      const header = '行维度,列维度,数量'
      const rows = this.pivotRows.map((item) => `${item.row || ''},${item.column || ''},${item.value || 0}`)
      const blob = new Blob([[header].concat(rows).join('\n')], { type: 'text/csv;charset=utf-8;' })
      const link = document.createElement('a')
      link.href = URL.createObjectURL(blob)
      link.download = 'tenant-pivot-report.csv'
      link.click()
      URL.revokeObjectURL(link.href)
    },
    // 生成治理任务后刷新数据质量指标，让管理员看到本次任务覆盖范围。
    async createDataQualityTasks() {
      await createTenantDataQualityTasks()
      await this.loadDataQualityDashboard()
      this.$message.success('数据质量治理任务已生成')
    },
    // 从数据质量指标跳转到对应业务列表，实际数据仍由后端权限控制。
    openQualityMetric(metric) {
      this.$router.push(metric.route || '/tenant/crm/customers')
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
    },
    moneyColumn(row, column, value) {
      return this.formatMoney(value)
    }
  },
  computed: {
    normalizedReportFilterText() {
      return `${this.reportFilters.startDate || '-'} 至 ${this.reportFilters.endDate || '-'} · ${this.reportFilters.allOwners ? '全员' : '当前成员'}`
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

.filter-card,
.data-quality-card {
  border: 1px solid #e5e7eb;
}

.filter-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.filter-head span {
  color: #64748b;
  font-size: 13px;
}

.report-metrics,
.report-entry-grid,
.quality-grid {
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

.quality-grid button {
  padding: 14px;
  text-align: left;
  background: #f8fafc;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
  cursor: pointer;
}

.report-metrics span {
  display: block;
  color: #64748b;
  font-size: 12px;
}

.quality-grid span {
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

.quality-grid strong {
  display: block;
  margin-top: 6px;
  color: #111827;
  font-size: 22px;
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
  .report-entry-grid,
  .quality-grid {
    grid-template-columns: 1fr;
  }

  .entry-content {
    align-items: flex-start;
    flex-direction: column;
  }
}
</style>
