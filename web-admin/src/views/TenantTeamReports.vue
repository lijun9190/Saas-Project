<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">CRM 团队分析</p>
        <h1>团队报表</h1>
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
        title="当前套餐未开通销售工作台，暂无法查看 CRM 团队报表。"
        type="warning"
        :closable="false"
        show-icon
      />

      <template v-else>
        <el-alert
          v-if="professionalLimited"
          class="reports-alert"
          title="专业版报表受套餐或权限限制，当前仅展示基础团队报表。"
          type="info"
          :closable="false"
          show-icon
        />

        <div class="reports-grid">
          <el-card shadow="never" class="report-card wide-card">
            <div slot="header" class="report-card-head">
              <strong>指标口径</strong>
              <span>团队报表导出会附带筛选条件、生成时间、操作者和成员指标口径。</span>
            </div>
            <ul class="metric-definition-list">
              <li v-for="item in metricDefinitions" :key="item">{{ item }}</li>
            </ul>
          </el-card>

          <el-card shadow="never" class="report-card">
            <div slot="header" class="report-card-head">
              <strong>老板看板</strong>
              <span>专业版汇总团队过程、转化和赢单结果。</span>
            </div>
            <div class="summary-grid">
              <div>
                <span>今日新增线索</span>
                <strong>{{ bossDashboard.summary.todayNewLeadCount || 0 }}</strong>
              </div>
              <div>
                <span>今日已跟进</span>
                <strong>{{ bossDashboard.summary.todayFollowedCount || 0 }}</strong>
              </div>
              <div>
                <span>逾期未跟进</span>
                <strong>{{ bossDashboard.summary.overdueFollowCount || 0 }}</strong>
              </div>
              <div>
                <span>本月赢单</span>
                <strong>{{ formatMoney(bossDashboard.summary.monthWonAmountCent) }}</strong>
              </div>
            </div>
          </el-card>

          <el-card shadow="never" class="report-card">
            <div slot="header" class="report-card-head">
              <strong>成员目标</strong>
              <span>成员目标直接复用销售工作台拆解结果，不在报表中心重复维护。</span>
            </div>
            <el-table :data="summary.memberGoalBreakdown || []" size="small" empty-text="暂无成员目标">
              <el-table-column prop="ownerName" label="成员" min-width="120" />
              <el-table-column label="目标" min-width="120">
                <template slot-scope="{ row }">{{ formatMoney(row.targetAmountCent) }}</template>
              </el-table-column>
              <el-table-column label="赢单" min-width="120">
                <template slot-scope="{ row }">{{ formatMoney(row.monthWonAmountCent) }}</template>
              </el-table-column>
              <el-table-column label="达成率" width="100">
                <template slot-scope="{ row }">{{ formatRate(row.attainmentRate) }}</template>
              </el-table-column>
              <el-table-column label="状态" width="110">
                <template slot-scope="{ row }">{{ goalStatusText(row.goalStatus) }}</template>
              </el-table-column>
            </el-table>
          </el-card>

          <el-card shadow="never" class="report-card wide-card">
            <div slot="header" class="report-card-head">
              <strong>成员排行 · 成员业绩钻取</strong>
              <span>专业版统计团队成员线索、跟进、客户、商机和目标完成情况。</span>
            </div>
            <el-table :data="bossDashboard.memberRanking" size="small" empty-text="暂无成员排行">
              <el-table-column prop="ownerName" label="成员" min-width="120" />
              <el-table-column prop="sevenDayLeadCount" label="7天线索" width="90" />
              <el-table-column prop="sevenDayFollowCount" label="7天跟进" width="90" />
              <el-table-column prop="sevenDayCustomerCount" label="7天客户" width="90" />
              <el-table-column label="目标" min-width="110">
                <template slot-scope="{ row }">{{ formatMoney(row.targetAmountCent) }}</template>
              </el-table-column>
              <el-table-column label="赢单" min-width="110">
                <template slot-scope="{ row }">{{ formatMoney(row.monthWonAmountCent) }}</template>
              </el-table-column>
              <el-table-column label="达成率" width="90">
                <template slot-scope="{ row }">{{ formatRate(row.attainmentRate) }}</template>
              </el-table-column>
              <el-table-column label="钻取" width="220">
                <template slot-scope="{ row }">
                  <el-button type="text" size="mini" @click="openOwnerDetail(row, 'customers')">客户</el-button>
                  <el-button type="text" size="mini" @click="openOwnerDetail(row, 'leads')">线索</el-button>
                  <el-button type="text" size="mini" @click="openOwnerDetail(row, 'opportunities')">商机</el-button>
                  <el-button type="text" size="mini" @click="openOwnerDetail(row, 'tasks')">任务</el-button>
                  <el-button type="text" size="mini" @click="loadMemberPerformanceDetail(row)">钻取</el-button>
                </template>
              </el-table-column>
            </el-table>
          </el-card>

          <el-card shadow="never" class="report-card wide-card">
            <div slot="header" class="report-card-head">
              <strong>成员业绩钻取</strong>
              <span>查看成员线索、客户、商机、跟进和赢单明细，普通成员只能查看本人。</span>
            </div>
            <div class="summary-grid">
              <div>
                <span>线索</span>
                <strong>{{ memberPerformanceDetail.leadCount || 0 }}</strong>
              </div>
              <div>
                <span>客户</span>
                <strong>{{ memberPerformanceDetail.customerCount || 0 }}</strong>
              </div>
              <div>
                <span>赢单</span>
                <strong>{{ memberPerformanceDetail.wonOpportunityCount || 0 }}</strong>
              </div>
              <div>
                <span>目标达成</span>
                <strong>{{ formatRate(memberPerformanceDetail.targetCompletionRate) }}</strong>
              </div>
            </div>
          </el-card>

          <el-card shadow="never" class="report-card wide-card">
            <div slot="header" class="report-card-head">
              <strong>输单原因</strong>
              <span>专业版按输单原因聚合数量和金额，用于复盘销售阻力。</span>
            </div>
            <el-table :data="bossDashboard.lossReasonStats" size="small" empty-text="暂无输单原因">
              <el-table-column prop="reason" label="原因" min-width="180" />
              <el-table-column prop="lostCount" label="数量" width="100" />
              <el-table-column label="金额" min-width="140">
                <template slot-scope="{ row }">{{ formatMoney(row.amountCent) }}</template>
              </el-table-column>
            </el-table>
          </el-card>

          <el-card shadow="never" class="report-card wide-card">
            <div slot="header" class="report-card-head">
              <strong>输单复盘</strong>
              <span>按竞争对手和复盘动作聚合金额，帮助团队沉淀下一步打法。</span>
            </div>
            <el-table :data="bossDashboard.lostReviewStats.closeTypeStats" size="small" empty-text="暂无关闭类型分布">
              <el-table-column prop="closeTypeName" label="关闭类型" min-width="140" />
              <el-table-column prop="closeCount" label="数量" width="100" />
              <el-table-column label="金额" min-width="140">
                <template slot-scope="{ row }">{{ formatMoney(row.amountCent) }}</template>
              </el-table-column>
            </el-table>
            <el-table :data="bossDashboard.lostReviewStats.competitorStats" size="small" empty-text="暂无竞争对手分布">
              <el-table-column prop="competitor" label="竞争对手" min-width="160" />
              <el-table-column prop="lostCount" label="数量" width="100" />
              <el-table-column label="金额" min-width="140">
                <template slot-scope="{ row }">{{ formatMoney(row.amountCent) }}</template>
              </el-table-column>
            </el-table>
            <el-table :data="bossDashboard.lostReviewStats.reviews" size="small" empty-text="暂无复盘明细">
              <el-table-column prop="name" label="商机" min-width="160" />
              <el-table-column label="关闭类型" min-width="110">
                <template slot-scope="{ row }">{{ row.closeTypeName || closeTypeName(row.closeType) }}</template>
              </el-table-column>
              <el-table-column label="关闭原因" min-width="160">
                <template slot-scope="{ row }">{{ row.closeReason || row.lossReason || '未标注' }}</template>
              </el-table-column>
              <el-table-column label="复盘说明" min-width="220">
                <template slot-scope="{ row }">{{ row.closeReview || row.lostReview }}</template>
              </el-table-column>
              <el-table-column label="下一步动作" min-width="220">
                <template slot-scope="{ row }">{{ row.closeNextStep || row.lostNextStep }}</template>
              </el-table-column>
            </el-table>
          </el-card>
        </div>
      </template>
    </div>
  </section>
</template>

<script>
import {
  fetchTenantBossDashboardLostReviewStats,
  fetchTenantBossDashboardLossReasonStats,
  fetchTenantBossDashboardMemberRanking,
  fetchTenantBossDashboardSummary,
  fetchTenantMemberPerformanceDetail,
  fetchTenantSalesWorkbench,
  exportTenantReport
} from '../api/tenant'
const { downloadCsvFile } = require('../utils/csvDownload')

export default {
  name: 'TenantTeamReports',
  data() {
    return {
      loading: false,
      featureLocked: false,
      professionalLimited: false,
      summary: {},
      bossDashboard: {
        summary: {},
        memberRanking: [],
        lossReasonStats: [],
        lostReviewStats: { closeTypeStats: [], competitorStats: [], reviews: [] }
      },
      memberPerformanceDetail: {}
    }
  },
  created() {
    this.loadReports()
  },
  computed: {
    metricDefinitions() {
      return [
        '成员目标=当前周期成员销售目标配置',
        '达成率=赢单金额除以目标金额',
        '成员排行=可见范围内成员线索、跟进、客户和赢单指标'
      ]
    }
  },
  methods: {
    // 加载团队报表基础数据，成员目标来自销售工作台摘要，专业统计按套餐单独加载。
    async loadReports() {
      this.loading = true
      this.featureLocked = false
      this.professionalLimited = false
      try {
        const response = await fetchTenantSalesWorkbench()
        this.summary = response.data.data || {}
        if (this.summary.professionalAnalytics) {
          await this.loadProfessionalReports()
        } else {
          this.professionalLimited = true
        }
      } catch (error) {
        this.featureLocked = true
        this.summary = {}
      } finally {
        this.loading = false
      }
    },
    // 专业版团队报表继续调用老板看板接口；失败只降级专业区块，不影响基础目标表。
    async loadProfessionalReports() {
      try {
        const responses = await Promise.all([
          fetchTenantBossDashboardSummary(),
          fetchTenantBossDashboardMemberRanking(),
          fetchTenantBossDashboardLossReasonStats(),
          fetchTenantBossDashboardLostReviewStats()
        ])
        this.bossDashboard.summary = responses[0].data.data || {}
        this.bossDashboard.memberRanking = responses[1].data.data || []
        this.bossDashboard.lossReasonStats = responses[2].data.data || []
        this.bossDashboard.lostReviewStats = responses[3].data.data || { closeTypeStats: [], competitorStats: [], reviews: [] }
      } catch (error) {
        this.professionalLimited = true
        this.bossDashboard = {
          summary: {},
          memberRanking: [],
          lossReasonStats: [],
          lostReviewStats: { closeTypeStats: [], competitorStats: [], reviews: [] }
        }
      }
    },
    // 返回报表中心入口页，团队报表只负责团队分析内容。
    openReportsHome() {
      this.$router.push({
        path: '/tenant/crm/reports'
      })
    },
    // 从成员排行钻取到业务明细，后端仍按当前用户角色限制 ownerUserId 可读范围。
    openOwnerDetail(row, target) {
      const query = { ownerUserId: row.ownerUserId }
      const paths = {
        customers: '/tenant/crm/customers',
        leads: '/tenant/crm/leads',
        opportunities: '/tenant/crm/opportunities',
        tasks: '/tenant/crm/sales-workbench'
      }
      this.$router.push({
        path: paths[target] || '/tenant/crm/reports/team',
        query
      })
    },
    // 加载成员业绩钻取详情，避免前端用排行数据自行推导目标完成率。
    async loadMemberPerformanceDetail(row) {
      const response = await fetchTenantMemberPerformanceDetail(row.ownerUserId, {})
      this.memberPerformanceDetail = response.data.data || {}
    },
    // 导出团队报表，导出审计和脱敏口径由后端统一处理。
    async exportReport() {
      const response = await exportTenantReport('team', {
        metricDefinitions: this.metricDefinitions
      })
      const result = response.data.data || {}
      downloadCsvFile(result.filename, result.content, 'team-report.csv')
    },
    formatMoney(amountCent) {
      const amount = Number(amountCent || 0) / 100
      return `${amount.toLocaleString('zh-CN', { minimumFractionDigits: 0, maximumFractionDigits: 0 })} 元`
    },
    formatRate(value) {
      return `${Number(value || 0)}%`
    },
    // 关闭类型中文展示，兼容旧接口未返回 closeTypeName 的数据。
    closeTypeName(closeType) {
      const labels = { won: '赢单', lost: '输单', invalid: '无效关闭' }
      return labels[closeType] || '未标注'
    },
    goalStatusText(value) {
      const labels = {
        achieved: '已达成',
        near: '接近达成',
        behind: '低于目标',
        notConfigured: '未配置目标'
      }
      return labels[value] || '未配置目标'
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
.summary-grid span {
  color: #64748b;
  font-size: 13px;
}

.summary-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.summary-grid div {
  padding: 12px;
  background: #f8fafc;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
}

.summary-grid span {
  display: block;
  font-size: 12px;
}

.summary-grid strong {
  display: block;
  margin-top: 6px;
  color: #111827;
  font-size: 18px;
}

.metric-definition-list {
  margin: 0;
  padding-left: 18px;
  color: #475569;
  line-height: 1.8;
}

@media (max-width: 960px) {
  .reports-grid,
  .summary-grid {
    grid-template-columns: 1fr;
  }
}
</style>
