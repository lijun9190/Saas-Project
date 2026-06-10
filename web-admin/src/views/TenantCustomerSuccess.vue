<template>
  <section class="customer-success-page">
    <div class="page-header">
      <div>
        <h1>客户成功工作台</h1>
        <p>高风险客户、续约建议、未处理工单、逾期待办和最近拜访</p>
      </div>
      <el-button icon="el-icon-refresh" :loading="loading" @click="loadWorkbench">刷新</el-button>
    </div>

    <el-form class="filter-bar" inline size="small">
      <el-form-item label="负责人">
        <tenant-member-select v-model="filters.ownerUserId" placeholder="请选择负责人" />
      </el-form-item>
      <el-form-item label="风险等级">
        <el-select v-model="filters.riskLevel" clearable placeholder="全部">
          <el-option label="高风险" value="high" />
          <el-option label="风险" value="risk" />
          <el-option label="关注" value="attention" />
        </el-select>
      </el-form-item>
      <el-form-item label="到期窗口">
        <el-select v-model="filters.expireWindowDays" clearable placeholder="全部">
          <el-option label="30 天内" :value="30" />
          <el-option label="60 天内" :value="60" />
          <el-option label="90 天内" :value="90" />
        </el-select>
      </el-form-item>
      <el-form-item label="客成阶段">
        <el-select v-model="filters.successStage" clearable placeholder="全部">
          <el-option label="活跃客户" value="active" />
          <el-option label="续约复盘" value="renewal_review" />
          <el-option label="风险客户" value="risk" />
          <el-option label="沉睡客户" value="sleeping" />
        </el-select>
      </el-form-item>
      <el-form-item label="工单状态">
        <el-select v-model="filters.ticketStatus" clearable placeholder="全部">
          <el-option label="待处理" value="open" />
          <el-option label="处理中" value="processing" />
          <el-option label="等待客户" value="waiting_customer" />
          <el-option label="已解决" value="resolved" />
        </el-select>
      </el-form-item>
      <el-form-item label="工单队列">
        <el-select v-model="filters.queueCode" clearable placeholder="全部">
          <el-option label="默认队列" value="default" />
          <el-option label="VIP 支持" value="vip_support" />
          <el-option label="交付支持" value="delivery_support" />
          <el-option label="技术支持" value="technical_support" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="el-icon-search" @click="loadWorkbench">筛选</el-button>
        <el-button icon="el-icon-refresh-left" @click="resetFilters">重置</el-button>
      </el-form-item>
    </el-form>

    <section class="operation-strip">
      <el-button size="small" type="primary" icon="el-icon-s-claim" :disabled="!filteredHighRiskCustomers.length" @click="batchMarkRiskProcessing">批量标记风险处理中</el-button>
      <el-button size="small" icon="el-icon-tickets" :disabled="!filteredHighRiskCustomers.length" @click="batchCreateRenewalPlaybookTasks">批量生成续约动作</el-button>
      <span>已选工单 {{ selectedTickets.length }}，SLA 超时 {{ breachedTicketCount }}</span>
    </section>

    <div class="metric-grid">
      <div>
        <span>高风险客户</span>
        <strong>{{ summary.highRiskCustomerCount || 0 }}</strong>
      </div>
      <div>
        <span>临期合同</span>
        <strong>{{ filteredExpiringContracts.length }}</strong>
      </div>
      <div>
        <span>续约建议</span>
        <strong>{{ filteredRenewalOpportunitySuggestions.length }}</strong>
      </div>
      <div>
        <span>未处理工单</span>
        <strong>{{ openTickets.length }}</strong>
      </div>
      <div>
        <span>逾期待办</span>
        <strong>{{ overdueFollowTasks.length }}</strong>
      </div>
    </div>

    <section class="data-panel metrics-panel" v-loading="metricsLoading">
      <h2>经营指标</h2>
      <div class="metric-grid">
        <div>
          <span>续约风险金额</span>
          <strong>{{ formatCent(successMetrics.renewalRiskAmountCent) }}</strong>
        </div>
        <div>
          <span>未解决工单</span>
          <strong>{{ successMetrics.unresolvedTicketCount || 0 }}</strong>
        </div>
        <div>
          <span>拜访覆盖率</span>
          <strong>{{ percentText(successMetrics.visitCoverageRate) }}</strong>
        </div>
        <div>
          <span>跟进完成率</span>
          <strong>{{ percentText(successMetrics.followCompletionRate) }}</strong>
        </div>
      </div>
      <div class="health-distribution">
        <strong>健康分分布</strong>
        <span v-for="item in healthLevelDistributionRows" :key="item.level">{{ item.label }} {{ item.count }}</span>
        <span v-if="!healthLevelDistributionRows.length">暂无健康分分布</span>
      </div>
      <div class="metric-descriptions">
        <span v-for="item in metricDescriptionRows" :key="item.key">{{ item.label }}：{{ item.text }}</span>
      </div>
    </section>

    <section class="data-panel">
      <h2>客户交接清单</h2>
      <el-form class="handoff-form" inline size="small">
        <el-form-item label="原负责人">
          <tenant-member-select v-model="handoffForm.fromOwnerUserId" placeholder="请选择原负责人" />
        </el-form-item>
        <el-form-item label="接收人">
          <tenant-member-select v-model="handoffForm.toOwnerUserId" scope="assignable" placeholder="请选择接收人" />
        </el-form-item>
        <el-form-item label="交接原因">
          <el-input v-model.trim="handoffForm.reason" placeholder="例如：客户成功接手续约经营" />
        </el-form-item>
        <el-form-item>
          <el-button icon="el-icon-document" :loading="handoffLoading" @click="loadHandoffPreview">预览清单</el-button>
          <el-button type="primary" icon="el-icon-s-check" :loading="handoffSubmitting" @click="submitCustomerHandoff">发起交接</el-button>
        </el-form-item>
      </el-form>
      <div class="handoff-summary">
        <span>联系人和关键附件随客户 360 汇总查看</span>
        <span>线索 {{ handoffPreview.leadCount || 0 }}</span>
        <span>客户 {{ handoffPreview.customerCount || 0 }}</span>
        <span>商机 {{ handoffPreview.opportunityCount || 0 }}</span>
        <span>待办 {{ handoffPreview.taskCount || 0 }}</span>
      </div>
      <el-form class="handoff-review" inline size="small">
        <el-form-item label="交接批次">
          <tenant-crm-object-select v-model="handoffReview.handoffId" object-type="handoff" status="pending" placeholder="请选择交接批次" />
        </el-form-item>
        <el-form-item label="确认或退回备注">
          <el-input v-model.trim="handoffReview.remark" placeholder="确认备注 / 退回备注" />
        </el-form-item>
        <el-form-item>
          <el-button type="success" icon="el-icon-check" :loading="handoffReviewing" @click="confirmCustomerHandoff">确认交接</el-button>
          <el-button type="warning" icon="el-icon-close" :loading="handoffReviewing" @click="rejectCustomerHandoff">退回交接</el-button>
        </el-form-item>
      </el-form>
    </section>

    <el-row :gutter="16">
      <el-col :xs="24" :lg="12">
        <section class="data-panel">
          <h2>高风险客户</h2>
          <el-table :data="filteredHighRiskCustomers" size="small" border v-loading="loading" empty-text="暂无高风险客户">
            <el-table-column prop="customerName" label="客户" min-width="160" />
            <el-table-column prop="lifecycleStage" label="客成阶段" width="100">
              <template slot-scope="{ row }">{{ successStageText(row.lifecycleStage) }}</template>
            </el-table-column>
            <el-table-column prop="riskLevel" label="风险等级" width="100">
              <template slot-scope="{ row }">
                <el-tag size="mini" type="danger">{{ riskLevelText(row.riskLevel) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="ownerUserId" label="负责人" width="90" />
            <el-table-column prop="riskAmountCent" label="风险金额" width="110">
              <template slot-scope="{ row }">{{ formatCent(row.riskAmountCent) }}</template>
            </el-table-column>
            <el-table-column label="动作" min-width="240" fixed="right">
              <template slot-scope="{ row }">
                <el-button size="mini" type="text" @click="openCustomer360(row)">客户360</el-button>
                <el-button size="mini" type="text" @click="openRiskDetail(row)">查看风险详情</el-button>
                <el-button size="mini" type="text" @click="createFollowTaskFromRisk(row)">创建待办</el-button>
                <el-button size="mini" type="text" @click="markRiskStatus(row, 'processing')">处理中</el-button>
                <el-button size="mini" type="text" @click="markRiskStatus(row, 'resolved')">已处理</el-button>
              </template>
            </el-table-column>
          </el-table>
        </section>
      </el-col>
      <el-col :xs="24" :lg="12">
        <section class="data-panel">
          <h2>续约建议</h2>
          <el-table :data="filteredRenewalOpportunitySuggestions" size="small" border v-loading="loading" empty-text="暂无续约建议">
            <el-table-column prop="customerName" label="客户" min-width="150" />
            <el-table-column prop="contractName" label="合同" min-width="150" />
            <el-table-column prop="expireDate" label="到期日" width="110" />
            <el-table-column prop="suggestionReason" label="建议原因" min-width="160" />
            <el-table-column label="动作" width="130">
              <template slot-scope="{ row }">
                <el-button size="mini" type="text" @click="createRenewalOpportunityFromSuggestion(row)">创建续约商机</el-button>
              </template>
            </el-table-column>
          </el-table>
        </section>
      </el-col>
    </el-row>

    <el-row :gutter="16">
      <el-col :xs="24" :lg="12">
        <section class="data-panel">
          <h2>未处理工单</h2>
          <el-table :data="filteredOperationalTickets" size="small" border v-loading="loading" empty-text="暂无未处理工单" @selection-change="handleTicketSelectionChange">
            <el-table-column type="selection" width="42" />
            <el-table-column prop="title" label="标题" min-width="170" />
            <el-table-column prop="priority" label="优先级" width="90" />
            <el-table-column prop="ticketStatus" label="状态" width="95" />
            <el-table-column prop="queueCode" label="队列" width="110" />
            <el-table-column prop="ownerUserId" label="负责人" width="90" />
            <el-table-column prop="firstResponseDueAt" label="首响期限" min-width="150" />
            <el-table-column prop="resolveDueAt" label="解决期限" min-width="150" />
            <el-table-column label="SLA" width="90">
              <template slot-scope="{ row }">
                <el-tag v-if="row.slaBreached" size="mini" type="danger">已超时</el-tag>
                <el-tag v-else-if="row.slaPaused" size="mini" type="info">暂停</el-tag>
                <el-tag v-else size="mini" type="success">计时中</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="escalationLevel" label="升级" width="70" />
            <el-table-column prop="reopenCount" label="复开" width="70" />
          </el-table>
        </section>
      </el-col>
      <el-col :xs="24" :lg="12">
        <section class="data-panel">
          <h2>逾期待办</h2>
          <el-table :data="overdueFollowTasks" size="small" border v-loading="loading" empty-text="暂无逾期待办">
            <el-table-column prop="title" label="待办" min-width="180" />
            <el-table-column prop="sourceType" label="来源" width="90" />
            <el-table-column prop="ownerUserId" label="负责人" width="90" />
            <el-table-column prop="dueAt" label="截止时间" min-width="150" />
          </el-table>
        </section>
      </el-col>
    </el-row>

    <section class="data-panel">
      <h2>最近拜访</h2>
      <el-table :data="recentVisits" size="small" border v-loading="loading" empty-text="暂无最近拜访">
        <el-table-column prop="purpose" label="拜访目的" min-width="180" />
        <el-table-column prop="visitStatus" label="状态" width="100" />
        <el-table-column prop="ownerUserId" label="负责人" width="90" />
        <el-table-column prop="plannedAt" label="计划时间" min-width="150" />
      </el-table>
    </section>

    <el-dialog title="续约风险详情" :visible.sync="riskDetailVisible" width="520px">
      <div v-if="riskDetail">
        <p><strong>客户：</strong>{{ riskDetail.customerName || riskDetail.customerId }}</p>
        <p><strong>风险等级：</strong>{{ riskLevelText(riskDetail.riskLevel) }}</p>
        <p><strong>风险金额：</strong>{{ formatCent(riskDetail.riskAmountCent) }}</p>
        <ul class="risk-reason-list">
          <li v-for="(reason, index) in riskReasons(riskDetail)" :key="index">
            {{ reason.message || reason.reason || reason.code || reason }}
          </li>
        </ul>
      </div>
    </el-dialog>
  </section>
</template>

<script>
import {
  confirmTenantCustomerHandoff,
  createTenantCustomerHandoff,
  createTenantFollowTask,
  createTenantRenewalOpportunity,
  fetchTenantCustomerSuccessMetrics,
  fetchTenantCustomerSuccessWorkbench,
  markTenantRenewalRiskStatus,
  previewTenantCustomerHandoff,
  rejectTenantCustomerHandoff
} from '../api/tenant'
import TenantMemberSelect from '../components/crm/TenantMemberSelect.vue'
import TenantCrmObjectSelect from '../components/crm/TenantCrmObjectSelect.vue'

export default {
  name: 'TenantCustomerSuccess',
  components: {
    TenantMemberSelect,
    TenantCrmObjectSelect
  },
  data() {
    return {
      loading: false,
      filters: {
        ownerUserId: '',
        riskLevel: '',
        expireWindowDays: '',
        successStage: '',
        ticketStatus: '',
        queueCode: ''
      },
      handoffLoading: false,
      handoffSubmitting: false,
      handoffReviewing: false,
      handoffForm: {
        fromOwnerUserId: '',
        toOwnerUserId: '',
        reason: ''
      },
      handoffPreview: {},
      handoffReview: {
        handoffId: '',
        remark: ''
      },
      riskDetailVisible: false,
      riskDetail: null,
      metricsLoading: false,
      successMetrics: {},
      workbench: {},
      selectedTickets: []
    }
  },
  computed: {
    summary() {
      return this.workbench.summary || {}
    },
    highRiskCustomers() {
      return this.workbench.highRiskCustomers || []
    },
    expiringContracts() {
      return this.workbench.expiringContracts || []
    },
    renewalOpportunitySuggestions() {
      return this.workbench.renewalOpportunitySuggestions || []
    },
    openTickets() {
      return this.workbench.openTickets || []
    },
    filteredOperationalTickets() {
      return this.filterTicketsForOperations(this.openTickets)
    },
    breachedTicketCount() {
      return this.filteredOperationalTickets.filter(row => row.slaBreached).length
    },
    overdueFollowTasks() {
      return this.workbench.overdueFollowTasks || []
    },
    recentVisits() {
      return this.workbench.recentVisits || []
    },
    filteredHighRiskCustomers() {
      if (!this.filters.riskLevel) {
        return this.filterBySuccessStage(this.highRiskCustomers)
      }
      return this.filterBySuccessStage(this.highRiskCustomers.filter(row => row.riskLevel === this.filters.riskLevel))
    },
    filteredExpiringContracts() {
      return this.filterByExpireWindow(this.expiringContracts)
    },
    filteredRenewalOpportunitySuggestions() {
      return this.filterByExpireWindow(this.renewalOpportunitySuggestions)
    },
    healthLevelDistributionRows() {
      const distribution = this.successMetrics.healthLevelDistribution || {}
      const labels = { healthy: '健康', attention: '关注', risk: '风险', high_risk: '高风险', unknown: '未知' }
      return Object.keys(distribution).map(level => ({ level, label: labels[level] || level, count: distribution[level] }))
    },
    metricDescriptionRows() {
      const descriptions = this.successMetrics.metricDescriptions || {}
      const labels = {
        renewalRiskAmountCent: '续约风险金额',
        visitCoverageRate: '拜访覆盖率',
        followCompletionRate: '跟进完成率'
      }
      return Object.keys(descriptions).map(key => ({ key, label: labels[key] || key, text: descriptions[key] }))
    }
  },
  created() {
    this.loadWorkbench()
  },
  methods: {
    // 加载客户成功工作台，后端先按登录态租户和负责人范围收敛。
    async loadWorkbench() {
      this.loading = true
      try {
        const params = this.buildWorkbenchParams()
        const response = await fetchTenantCustomerSuccessWorkbench(params)
        this.workbench = response.data.data || {}
        await this.loadSuccessMetrics(params)
      } catch (error) {
        this.workbench = {}
        this.$message.error('客户成功工作台加载失败')
      } finally {
        this.loading = false
      }
    },
    // 加载客户成功经营指标，指标口径说明由后端返回并在页面展示。
    async loadSuccessMetrics(params) {
      this.metricsLoading = true
      try {
        const response = await fetchTenantCustomerSuccessMetrics(params || this.buildWorkbenchParams())
        this.successMetrics = response.data.data || {}
      } catch (error) {
        this.successMetrics = {}
        this.$message.error('客户成功经营指标加载失败')
      } finally {
        this.metricsLoading = false
      }
    },
    // 构造工作台筛选参数，前端不提交租户编号，避免绕过服务端租户边界。
    buildWorkbenchParams() {
      const params = {}
      if (this.filters.ownerUserId) {
        params.ownerUserId = this.filters.ownerUserId
      }
      if (this.filters.riskLevel) {
        params.riskLevel = this.filters.riskLevel
      }
      if (this.filters.expireWindowDays) {
        params.expireWindowDays = this.filters.expireWindowDays
      }
      if (this.filters.successStage) {
        params.successStage = this.filters.successStage
      }
      if (this.filters.ticketStatus) {
        params.ticketStatus = this.filters.ticketStatus
      }
      if (this.filters.queueCode) {
        params.queueCode = this.filters.queueCode
      }
      return params
    },
    // 重置筛选后重新读取工作台，确保页面展示服务端当前可见范围。
    resetFilters() {
      this.filters = { ownerUserId: '', riskLevel: '', expireWindowDays: '', successStage: '', ticketStatus: '', queueCode: '' }
      this.loadWorkbench()
    },
    // 工单运营筛选只在后端已返回的授权工单上继续收敛。
    filterTicketsForOperations(rows) {
      return rows.filter(row => {
        const statusMatched = !this.filters.ticketStatus || row.ticketStatus === this.filters.ticketStatus
        const queueMatched = !this.filters.queueCode || row.queueCode === this.filters.queueCode
        return statusMatched && queueMatched
      })
    },
    // 客成阶段筛选复用客户生命周期字段，普通成员仍只能看到服务端返回范围。
    filterBySuccessStage(rows) {
      if (!this.filters.successStage) {
        return rows
      }
      return rows.filter(row => row.lifecycleStage === this.filters.successStage || row.successStage === this.filters.successStage)
    },
    // 到期窗口只在后端已授权数据上继续收敛，不能扩大普通成员可见范围。
    filterByExpireWindow(rows) {
      const days = Number(this.filters.expireWindowDays || 0)
      if (!days) {
        return rows
      }
      const now = new Date()
      const end = new Date(now.getTime() + days * 24 * 60 * 60 * 1000)
      return rows.filter(row => {
        const rawDate = row.expireDate || row.contractExpireDate || row.renewalDate
        if (!rawDate) {
          return false
        }
        const date = new Date(rawDate)
        return !Number.isNaN(date.getTime()) && date >= now && date <= end
      })
    },
    riskLevelText(level) {
      const labels = { high: '高风险', risk: '风险', attention: '关注' }
      return labels[level] || level || '-'
    },
    successStageText(stage) {
      const labels = { active: '活跃客户', renewal_review: '续约复盘', risk: '风险客户', sleeping: '沉睡客户' }
      return labels[stage] || stage || '-'
    },
    formatCent(value) {
      const amount = Number(value || 0) / 100
      return `￥${amount.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
    },
    percentText(value) {
      return `${Number(value || 0)}%`
    },
    // 预览交接清单只读取服务端统计，不提前改写负责人。
    async loadHandoffPreview() {
      if (!this.handoffForm.fromOwnerUserId) {
        this.$message.warning('请先填写原负责人')
        return
      }
      this.handoffLoading = true
      try {
        const response = await previewTenantCustomerHandoff({ fromOwnerUserId: this.handoffForm.fromOwnerUserId })
        this.handoffPreview = response.data.data || {}
      } catch (error) {
        this.handoffPreview = {}
        this.$message.error('交接清单预览失败')
      } finally {
        this.handoffLoading = false
      }
    },
    // 发起客户交接，后端统一更新客户、线索、商机和待办负责人并记录批次。
    async submitCustomerHandoff() {
      if (!this.handoffForm.fromOwnerUserId || !this.handoffForm.toOwnerUserId || !this.handoffForm.reason) {
        this.$message.warning('请完整填写交接信息')
        return
      }
      this.handoffSubmitting = true
      try {
        const response = await createTenantCustomerHandoff(this.handoffForm)
        const data = response.data.data || {}
        this.handoffReview.handoffId = data.handoverId || data.id || ''
        this.$message.success('交接已发起')
        await this.loadHandoffPreview()
      } catch (error) {
        this.$message.error('交接发起失败')
      } finally {
        this.handoffSubmitting = false
      }
    },
    // 确认交接批次，确认人和租户边界由后端登录态写入。
    async confirmCustomerHandoff() {
      await this.reviewCustomerHandoff('confirm')
    },
    // 退回交接批次，退回备注会保存在交接复核字段。
    async rejectCustomerHandoff() {
      await this.reviewCustomerHandoff('reject')
    },
    // 统一处理交接确认或退回动作，避免两个按钮重复校验逻辑。
    async reviewCustomerHandoff(action) {
      if (!this.handoffReview.handoffId) {
        this.$message.warning('请选择交接批次')
        return
      }
      this.handoffReviewing = true
      try {
        if (action === 'confirm') {
          await confirmTenantCustomerHandoff(this.handoffReview.handoffId, { remark: this.handoffReview.remark })
          this.$message.success('交接已确认')
        } else {
          await rejectTenantCustomerHandoff(this.handoffReview.handoffId, { remark: this.handoffReview.remark })
          this.$message.success('交接已退回')
        }
      } catch (error) {
        this.$message.error('交接复核失败')
      } finally {
        this.handoffReviewing = false
      }
    },
    // 从高风险客户创建跟进待办，任务实际写入由后端跟进任务接口完成。
    async createFollowTaskFromRisk(row) {
      if (!row || !row.customerId) {
        return
      }
      try {
        await createTenantFollowTask({
          sourceType: 'customer',
          sourceId: row.customerId,
          title: `处理续约风险：${row.customerName || row.customerId}`,
          ownerUserId: row.ownerUserId,
          dueAt: row.suggestedDueAt || null
        })
        this.$message.success('待办已创建')
        await this.loadWorkbench()
      } catch (error) {
        this.$message.error('待办创建失败')
      }
    },
    // 打开客户 360 详情页入口，具体客户数据仍由客户页面按登录态重新加载。
    openCustomer360(row) {
      if (!row || !row.customerId) {
        return
      }
      this.$router.push({ path: '/tenant/crm/customers', query: { customerId: row.customerId } })
    },
    // 从续约建议创建续约商机，复用合同续约商机接口并刷新工作台。
    async createRenewalOpportunityFromSuggestion(row) {
      const contractId = row && (row.contractId || row.sourceContractId)
      if (!contractId) {
        this.$message.warning('缺少合同编号，无法创建续约商机')
        return
      }
      try {
        await createTenantRenewalOpportunity(contractId)
        this.$message.success('续约商机已创建')
        await this.loadWorkbench()
      } catch (error) {
        this.$message.error('续约商机创建失败')
      }
    },
    // 展示风险原因和建议动作，不在前端改写风险状态。
    openRiskDetail(row) {
      this.riskDetail = row
      this.riskDetailVisible = true
    },
    // 标记风险处理状态，状态闭环由后端写入 crm_renewal_risk_handle_record。
    async markRiskStatus(row, status) {
      if (!row || !row.customerId) {
        return
      }
      try {
        await markTenantRenewalRiskStatus({
          customerId: row.customerId,
          riskWindowKey: row.riskWindowKey || `${row.customerId}:current`,
          status,
          remark: status === 'resolved' ? '客户成功工作台标记已处理' : '客户成功工作台标记处理中'
        })
        this.$message.success('风险状态已更新')
        await this.loadWorkbench()
      } catch (error) {
        this.$message.error('风险状态更新失败')
      }
    },
    // 批量标记当前筛选出的风险客户处理中，逐条调用后端风险处理闭环接口。
    async batchMarkRiskProcessing() {
      const rows = this.filteredHighRiskCustomers
      if (!rows.length) {
        return
      }
      try {
        await Promise.all(rows.map(row => markTenantRenewalRiskStatus({
          customerId: row.customerId,
          riskWindowKey: row.riskWindowKey || `${row.customerId}:current`,
          status: 'processing',
          remark: '客户成功工作台批量标记处理中'
        })))
        this.$message.success('风险已批量标记处理中')
        await this.loadWorkbench()
      } catch (error) {
        this.$message.error('批量标记失败')
      }
    },
    // 批量生成续约 playbook 待办，沿用站内待办接口，不承诺外部触达。
    async batchCreateRenewalPlaybookTasks() {
      const rows = this.filteredHighRiskCustomers
      if (!rows.length) {
        return
      }
      const actions = [
        { title: '确认续约决策链', content: '补齐联系人和决策信息' },
        { title: '复盘使用价值', content: '整理客户已获得价值' },
        { title: '清理未结工单', content: '优先处理续约前阻塞问题' },
        { title: '准备续约方案', content: '形成站内续约跟进计划' }
      ]
      try {
        await Promise.all(rows.flatMap(row => actions.map(action => createTenantFollowTask({
          sourceType: 'customer',
          sourceId: row.customerId,
          title: action.title,
          content: action.content,
          ownerUserId: row.ownerUserId,
          dueAt: null
        }))))
        this.$message.success('续约动作已生成')
        await this.loadWorkbench()
      } catch (error) {
        this.$message.error('续约动作生成失败')
      }
    },
    // 记录工单多选状态，批量工单动作由后端权限接口逐项校验。
    handleTicketSelectionChange(selection) {
      this.selectedTickets = selection || []
    },
    riskReasons(row) {
      return row && Array.isArray(row.riskReasons) ? row.riskReasons : []
    }
  }
}
</script>

<style scoped>
.customer-success-page {
  padding: 24px;
}

.page-header,
.filter-bar,
.metric-grid,
.data-panel {
  margin-bottom: 16px;
}

.page-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
}

.page-header h1,
.data-panel h2 {
  margin: 0 0 8px;
}

.page-header p {
  margin: 0;
  color: #64748b;
}

.metric-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: 12px;
}

.metric-grid > div,
.data-panel {
  border: 1px solid #dcdfe6;
  border-radius: 6px;
  background: #ffffff;
}

.metric-grid > div {
  padding: 14px;
}

.data-panel {
  padding: 16px;
}

.metric-grid span {
  display: block;
  margin-bottom: 8px;
  color: #64748b;
}

.metric-grid strong {
  color: #0f172a;
  font-size: 24px;
}

.handoff-form,
.handoff-review {
  margin-bottom: 10px;
}

.handoff-summary {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-bottom: 12px;
  color: #475569;
  font-size: 13px;
}

.handoff-summary span {
  padding: 4px 8px;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 6px;
}

.risk-reason-list {
  margin: 10px 0 0;
  padding-left: 20px;
  color: #475569;
}

@media (max-width: 760px) {
  .customer-success-page {
    padding: 16px;
  }

  .page-header {
    align-items: stretch;
    flex-direction: column;
  }

  .filter-bar {
    display: flex;
    flex-direction: column;
  }
}
</style>
