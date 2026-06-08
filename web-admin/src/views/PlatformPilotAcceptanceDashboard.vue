<template>
  <section class="pilot-acceptance-page" v-loading="loading">
    <div class="page-head pilot-acceptance-head">
      <div>
        <p class="eyebrow">平台管理后台</p>
        <h1>试点验收</h1>
      </div>
      <div class="pilot-acceptance-filters">
        <el-input-number
          v-model="tenantIdFilter"
          size="small"
          :min="1"
          controls-position="right"
          placeholder="租户ID"
          class="tenant-filter"
        />
        <el-input
          v-model.trim="versionNoFilter"
          size="small"
          placeholder="试点版本"
          clearable
          class="version-filter"
        />
        <el-select
          v-model="acceptanceStatusFilter"
          clearable
          size="small"
          placeholder="验收状态"
          class="acceptance-status-filter"
        >
          <el-option v-for="item in acceptanceStatusOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
        <el-input-number
          v-model="ownerUserIdFilter"
          size="small"
          :min="1"
          controls-position="right"
          placeholder="负责人ID"
          class="owner-filter"
        />
        <el-button type="primary" size="small" icon="el-icon-search" @click="loadAcceptanceRows">查询</el-button>
        <el-button size="small" @click="resetFilters">重置</el-button>
      </div>
    </div>

    <el-alert
      title="试点验收看板只展示聚合指标、状态和问题/清单摘要，不展示租户客户、合同、附件或报表明细。"
      type="info"
      show-icon
      :closable="false"
      class="dashboard-alert"
    />

    <div class="metric-grid pilot-acceptance-metrics">
      <div class="metric"><span>试点租户</span><strong>{{ filteredAcceptanceRows.length }}</strong></div>
      <div class="metric"><span>阻塞中</span><strong>{{ statusCount('blocked') }}</strong></div>
      <div class="metric"><span>待复验</span><strong>{{ statusCount('pending_review') }}</strong></div>
      <div class="metric"><span>已通过</span><strong>{{ statusCount('accepted') }}</strong></div>
    </div>

    <div class="section-panel acceptance-table-panel">
      <div class="section-head">
        <div>
          <h2>试点验收队列</h2>
          <p>验收结论只用于内部扩大试点判断，不触发生产部署、计费或外部通知。</p>
        </div>
      </div>
      <el-table :data="filteredAcceptanceRows" size="small" border empty-text="暂无试点验收租户">
        <el-table-column prop="tenantId" label="租户ID" width="90" />
        <el-table-column prop="tenantName" label="企业" min-width="150">
          <template slot-scope="{ row }">{{ row.tenantName || row.name || '-' }}</template>
        </el-table-column>
        <el-table-column label="验收状态" min-width="110">
          <template slot-scope="{ row }">
            <el-tag size="mini" :type="acceptanceStatusTagType(row.acceptanceStatus || row.pilotStatus)">
              {{ acceptanceStatusLabel(row.acceptanceStatus || row.pilotStatus) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="门禁结论" min-width="110">
          <template slot-scope="{ row }">
            <el-tag size="mini" :type="readinessTagType(row.readinessStatus)">
              {{ readinessStatusLabel(row.readinessStatus) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="currentVersionNo" label="当前版本" min-width="110">
          <template slot-scope="{ row }">{{ row.currentVersionNo || '未发布' }}</template>
        </el-table-column>
        <el-table-column label="验收结论" min-width="180">
          <template slot-scope="{ row }">{{ row.acceptanceConclusion || row.acceptanceSuggestion || '-' }}</template>
        </el-table-column>
        <el-table-column prop="operatorUserId" label="负责人" width="100">
          <template slot-scope="{ row }">{{ row.acceptanceOwnerUserId || row.operatorUserId || '-' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="360">
          <template slot-scope="{ row }">
            <div class="pilot-acceptance-actions">
              <el-button type="text" @click="openMetrics(row)">指标</el-button>
              <el-button type="text" @click="openBlockingIssues(row)">阻塞问题</el-button>
              <el-button type="text" @click="openStatusDialog(row)">验收状态</el-button>
              <el-button type="text" @click="openChecklist(row)">回归清单</el-button>
              <el-button type="text" @click="openGateDetail(row)">发布门禁</el-button>
              <el-button type="text" @click="openFeedbackDetail(row)">反馈问题</el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog title="试点验收指标" :visible.sync="metricsDialogVisible" width="760px">
      <div v-loading="metricsLoading">
        <el-descriptions v-if="metricsDetail" :column="3" border size="small">
          <el-descriptions-item label="租户ID">{{ metricsDetail.tenantId }}</el-descriptions-item>
          <el-descriptions-item label="健康状态">{{ healthStatusLabel(metricsDetail.healthStatus) }}</el-descriptions-item>
          <el-descriptions-item label="验收建议">
            {{ acceptanceSuggestionLabel(metricsDetail.acceptanceSuggestion) }}
          </el-descriptions-item>
          <el-descriptions-item label="近30天登录">
            {{ metricValue(metricsDetail.activitySummary, 'recentLoginCount') }}
          </el-descriptions-item>
          <el-descriptions-item label="核心流程">
            {{ metricValue(metricsDetail.coreFlowSummary, 'coreFlowUsageCount') }}
          </el-descriptions-item>
          <el-descriptions-item label="报表使用">
            {{ metricValue(metricsDetail.reportSummary, 'reportUsageCount') }}
          </el-descriptions-item>
          <el-descriptions-item label="导入完成">
            {{ metricValue(metricsDetail.importSummary, 'completedImportCount') }}
          </el-descriptions-item>
          <el-descriptions-item label="反馈数量">
            {{ metricValue(metricsDetail.feedbackSummary, 'feedbackCount') }}
          </el-descriptions-item>
          <el-descriptions-item label="阻塞问题">
            {{ metricValue(metricsDetail.issueSummary, 'blockingIssueCount') }}
          </el-descriptions-item>
        </el-descriptions>
        <h3 class="detail-title">建议动作</h3>
        <ul class="suggestion-list">
          <li v-for="item in suggestedActions" :key="item">{{ item }}</li>
          <li v-if="!suggestedActions.length">暂无建议动作</li>
        </ul>
      </div>
      <span slot="footer">
        <el-button @click="metricsDialogVisible = false">关闭</el-button>
      </span>
    </el-dialog>

    <el-dialog title="阻塞试点问题" :visible.sync="blockingDialogVisible" width="820px">
      <el-table v-loading="blockingLoading" :data="blockingIssueRows" size="small" border empty-text="暂无阻塞问题">
        <el-table-column prop="id" label="问题ID" width="90" />
        <el-table-column prop="title" label="标题" min-width="180" />
        <el-table-column label="优先级" width="100">
          <template slot-scope="{ row }">{{ row.priority || '-' }}</template>
        </el-table-column>
        <el-table-column label="严重级别" width="100">
          <template slot-scope="{ row }">{{ row.severity || '-' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template slot-scope="{ row }">{{ row.status || '-' }}</template>
        </el-table-column>
        <el-table-column prop="ownerUserId" label="负责人" width="100" />
      </el-table>
      <span slot="footer">
        <el-button @click="blockingDialogVisible = false">关闭</el-button>
      </span>
    </el-dialog>

    <el-dialog title="维护验收状态" :visible.sync="statusDialogVisible" width="560px">
      <el-form class="acceptance-status-form" :model="acceptanceStatusForm" label-width="110px" size="small">
        <el-form-item label="验收状态">
          <el-select v-model="acceptanceStatusForm.status" placeholder="请选择验收状态">
            <el-option v-for="item in acceptanceStatusOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="负责人">
          <el-input-number v-model="acceptanceStatusForm.acceptanceOwnerUserId" :min="1" controls-position="right" />
        </el-form-item>
        <el-form-item label="验收时间">
          <el-date-picker
            v-model="acceptanceStatusForm.acceptanceAt"
            type="datetime"
            value-format="yyyy-MM-ddTHH:mm:ss"
            placeholder="选择验收时间"
          />
        </el-form-item>
        <el-form-item label="结论">
          <el-input v-model.trim="acceptanceStatusForm.conclusion" maxlength="500" show-word-limit />
        </el-form-item>
        <el-form-item label="备注">
          <el-input
            v-model.trim="acceptanceStatusForm.remark"
            type="textarea"
            :rows="4"
            maxlength="1000"
            show-word-limit
          />
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button @click="statusDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveAcceptanceStatus">保存</el-button>
      </span>
    </el-dialog>

    <el-dialog title="发布回归清单" :visible.sync="checklistDialogVisible" width="900px">
      <div v-loading="checklistLoading">
        <div class="checklist-toolbar">
          <span>版本：{{ checklistVersionNo || '-' }}</span>
          <el-button size="small" type="primary" @click="initializeChecklist">初始化清单</el-button>
        </div>
        <el-table class="regression-checklist-table" :data="checklistRows" size="small" border empty-text="暂无回归清单">
          <el-table-column prop="checklistItem" label="编码" width="130" />
          <el-table-column prop="itemName" label="项目" min-width="130" />
          <el-table-column label="状态" width="110">
            <template slot-scope="{ row }">
              <el-tag size="mini" :type="checklistStatusTagType(row.status)">
                {{ checklistStatusLabel(row.status) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="remark" label="备注" min-width="180" />
          <el-table-column prop="linkedIssueId" label="关联问题" width="100">
            <template slot-scope="{ row }">{{ row.linkedIssueId || '-' }}</template>
          </el-table-column>
          <el-table-column label="操作" width="90">
            <template slot-scope="{ row }">
              <el-button type="text" @click="openChecklistEdit(row)">更新</el-button>
            </template>
          </el-table-column>
        </el-table>
        <div v-if="editingChecklistItem" class="checklist-edit-form">
          <el-select v-model="regressionStatus" size="small" placeholder="状态">
            <el-option v-for="item in checklistStatusOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
          <el-input v-model.trim="regressionRemark" size="small" placeholder="备注" />
          <el-input-number
            v-model="linkedIssueId"
            size="small"
            :min="1"
            controls-position="right"
            placeholder="问题ID"
          />
          <el-button size="small" type="primary" :loading="saving" @click="saveChecklistItem">保存</el-button>
        </div>
      </div>
      <span slot="footer">
        <el-button @click="checklistDialogVisible = false">关闭</el-button>
      </span>
    </el-dialog>
  </section>
</template>

<script>
import {
  fetchPlatformPilotAcceptanceBlockingIssues,
  fetchPlatformPilotAcceptanceMetrics,
  fetchPlatformPilotRegressionChecklist,
  fetchPlatformPilotReleaseWorkbench,
  initializePlatformPilotRegressionChecklist,
  updatePlatformPilotAcceptanceStatus,
  updatePlatformPilotRegressionChecklistItem
} from '../api/platform'

const acceptanceStatusOptions = [
  { label: '未开始', value: 'not_started' },
  { label: '试点中', value: 'trial' },
  { label: '阻塞中', value: 'blocked' },
  { label: '待复验', value: 'pending_review' },
  { label: '已通过', value: 'accepted' },
  { label: '已退出', value: 'exited' }
]

const checklistStatusOptions = [
  { label: '待检查', value: 'pending' },
  { label: '通过', value: 'passed' },
  { label: '失败', value: 'failed' },
  { label: '跳过', value: 'skipped' }
]

// 统一规整接口返回数组，避免空响应破坏表格渲染。
function normalizeRows(rows) {
  return Array.isArray(rows) ? rows : []
}

// 创建验收状态表单默认值。
function createDefaultAcceptanceStatusForm() {
  return {
    status: 'trial',
    acceptanceOwnerUserId: undefined,
    acceptanceAt: '',
    conclusion: '',
    remark: ''
  }
}

export default {
  name: 'PlatformPilotAcceptanceDashboard',
  // 初始化试点验收看板筛选、列表和弹窗状态。
  data() {
    return {
      loading: false,
      saving: false,
      acceptanceRows: [],
      tenantIdFilter: undefined,
      versionNoFilter: '',
      acceptanceStatusFilter: '',
      ownerUserIdFilter: undefined,
      selectedTenant: null,
      metricsDialogVisible: false,
      metricsLoading: false,
      metricsDetail: null,
      blockingDialogVisible: false,
      blockingLoading: false,
      blockingIssueRows: [],
      statusDialogVisible: false,
      acceptanceStatusForm: createDefaultAcceptanceStatusForm(),
      checklistDialogVisible: false,
      checklistLoading: false,
      checklistVersionNo: '',
      checklistRows: [],
      editingChecklistItem: null,
      regressionStatus: 'pending',
      regressionRemark: '',
      linkedIssueId: undefined,
      acceptanceStatusOptions,
      checklistStatusOptions
    }
  },
  computed: {
    // 根据页面筛选条件收敛试点验收队列。
    filteredAcceptanceRows() {
      return this.acceptanceRows.filter(row => {
        if (this.tenantIdFilter && row.tenantId !== this.tenantIdFilter) {
          return false
        }
        if (this.versionNoFilter && row.currentVersionNo !== this.versionNoFilter) {
          return false
        }
        if (this.acceptanceStatusFilter && (row.acceptanceStatus || row.pilotStatus) !== this.acceptanceStatusFilter) {
          return false
        }
        return !this.ownerUserIdFilter || row.acceptanceOwnerUserId === this.ownerUserIdFilter ||
          row.operatorUserId === this.ownerUserIdFilter
      })
    },
    // 指标详情建议动作统一做数组兜底。
    suggestedActions() {
      return this.metricsDetail && Array.isArray(this.metricsDetail.suggestedActions)
        ? this.metricsDetail.suggestedActions
        : []
    }
  },
  created() {
    this.loadAcceptanceRows()
  },
  methods: {
    // 加载试点租户队列，复用发布工作台聚合数据作为验收看板入口。
    async loadAcceptanceRows() {
      this.loading = true
      try {
        const response = await fetchPlatformPilotReleaseWorkbench({})
        this.acceptanceRows = normalizeRows(response.data.data)
      } finally {
        this.loading = false
      }
    },
    // 重置筛选并重新加载验收队列。
    async resetFilters() {
      this.tenantIdFilter = undefined
      this.versionNoFilter = ''
      this.acceptanceStatusFilter = ''
      this.ownerUserIdFilter = undefined
      await this.loadAcceptanceRows()
    },
    statusCount(status) {
      return this.filteredAcceptanceRows.filter(row => (row.acceptanceStatus || row.pilotStatus) === status).length
    },
    // 打开验收指标弹窗，指标接口只返回聚合摘要。
    async openMetrics(row) {
      this.selectedTenant = row
      this.metricsDialogVisible = true
      this.metricsLoading = true
      this.metricsDetail = null
      try {
        const response = await fetchPlatformPilotAcceptanceMetrics(row.tenantId)
        this.metricsDetail = response.data.data || {}
      } finally {
        this.metricsLoading = false
      }
    },
    // 打开阻塞问题弹窗，只展示问题基础字段。
    async openBlockingIssues(row) {
      this.selectedTenant = row
      this.blockingDialogVisible = true
      this.blockingLoading = true
      this.blockingIssueRows = []
      try {
        const response = await fetchPlatformPilotAcceptanceBlockingIssues(row.tenantId)
        const data = response.data.data || {}
        this.blockingIssueRows = normalizeRows(data.blockingIssues)
      } finally {
        this.blockingLoading = false
      }
    },
    // 打开验收状态维护弹窗，默认带入当前负责人和状态。
    openStatusDialog(row) {
      this.selectedTenant = row
      this.acceptanceStatusForm = createDefaultAcceptanceStatusForm()
      this.acceptanceStatusForm.status = row.acceptanceStatus || row.pilotStatus || 'trial'
      this.acceptanceStatusForm.acceptanceOwnerUserId = row.acceptanceOwnerUserId || row.operatorUserId || undefined
      this.acceptanceStatusForm.conclusion = row.acceptanceConclusion || ''
      this.statusDialogVisible = true
    },
    // 保存验收状态，后端写入状态历史和平台审计。
    async saveAcceptanceStatus() {
      if (!this.selectedTenant) {
        return
      }
      this.saving = true
      try {
        await updatePlatformPilotAcceptanceStatus(this.selectedTenant.tenantId, this.acceptanceStatusForm)
        this.statusDialogVisible = false
        await this.loadAcceptanceRows()
      } finally {
        this.saving = false
      }
    },
    // 打开指定版本的回归清单弹窗。
    async openChecklist(row) {
      const versionNo = this.versionNoFilter || row.currentVersionNo
      if (!versionNo) {
        this.$message.warning('请先选择或发布试点版本')
        return
      }
      this.selectedTenant = row
      this.checklistVersionNo = versionNo
      this.checklistDialogVisible = true
      await this.loadChecklistRows()
    },
    // 初始化回归清单，已存在清单项由后端保持幂等。
    async initializeChecklist() {
      if (!this.selectedTenant || !this.checklistVersionNo) {
        return
      }
      this.checklistLoading = true
      try {
        const response = await initializePlatformPilotRegressionChecklist(
          this.selectedTenant.tenantId,
          this.checklistVersionNo
        )
        this.checklistRows = normalizeRows(response.data.data)
      } finally {
        this.checklistLoading = false
      }
    },
    // 加载当前租户和版本的回归清单项。
    async loadChecklistRows() {
      if (!this.selectedTenant || !this.checklistVersionNo) {
        return
      }
      this.checklistLoading = true
      try {
        const response = await fetchPlatformPilotRegressionChecklist(this.selectedTenant.tenantId, this.checklistVersionNo)
        this.checklistRows = normalizeRows(response.data.data)
      } finally {
        this.checklistLoading = false
      }
    },
    // 打开清单项更新表单。
    openChecklistEdit(row) {
      this.editingChecklistItem = row
      this.regressionStatus = row.status || 'pending'
      this.regressionRemark = row.remark || ''
      this.linkedIssueId = row.linkedIssueId || undefined
    },
    // 保存回归清单项状态，失败项必须关联问题编号。
    async saveChecklistItem() {
      if (!this.selectedTenant || !this.editingChecklistItem) {
        return
      }
      this.saving = true
      try {
        await updatePlatformPilotRegressionChecklistItem(this.selectedTenant.tenantId, this.editingChecklistItem.id, {
          status: this.regressionStatus,
          remark: this.regressionRemark,
          linkedIssueId: this.linkedIssueId
        })
        this.editingChecklistItem = null
        await this.loadChecklistRows()
      } finally {
        this.saving = false
      }
    },
    // 跳转到试点发布门禁页面，供平台查看发布门禁详情。
    openGateDetail(row) {
      this.$router.push({ path: '/platform/pilot-release', query: { tenantId: row.tenantId } })
    },
    // 跳转到反馈问题页面，供平台查看反馈和问题详情。
    openFeedbackDetail(row) {
      this.$router.push({ path: '/platform/pilot-feedback', query: { tenantId: row.tenantId } })
    },
    metricValue(summary, key) {
      return summary && summary[key] != null ? summary[key] : 0
    },
    acceptanceStatusLabel(status) {
      const item = acceptanceStatusOptions.find(option => option.value === status)
      return item ? item.label : status || '待核对'
    },
    acceptanceStatusTagType(status) {
      if (status === 'accepted') {
        return 'success'
      }
      if (status === 'blocked' || status === 'exited') {
        return 'danger'
      }
      if (status === 'trial' || status === 'pending_review') {
        return 'warning'
      }
      return 'info'
    },
    readinessStatusLabel(status) {
      return {
        ready: '可进入',
        warning: '有警告',
        blocked: '阻塞',
        unchecked: '未检查'
      }[status] || '待核对'
    },
    readinessTagType(status) {
      if (status === 'ready') {
        return 'success'
      }
      if (status === 'blocked' || status === 'unchecked') {
        return 'danger'
      }
      return 'warning'
    },
    healthStatusLabel(status) {
      return {
        healthy: '健康',
        attention: '需关注',
        high_risk: '高风险',
        unknown: '待核对'
      }[status] || status || '待核对'
    },
    acceptanceSuggestionLabel(value) {
      return {
        continue_pilot: '继续试点',
        repair_then_review: '修复后复验',
        ready_to_convert: '可转正式',
        pause_pilot: '暂停试点'
      }[value] || value || '待核对'
    },
    checklistStatusLabel(status) {
      const item = checklistStatusOptions.find(option => option.value === status)
      return item ? item.label : status || '-'
    },
    checklistStatusTagType(status) {
      if (status === 'passed') {
        return 'success'
      }
      if (status === 'failed') {
        return 'danger'
      }
      if (status === 'skipped') {
        return 'info'
      }
      return 'warning'
    }
  }
}
</script>

<style scoped>
.pilot-acceptance-page {
  color: #111827;
}

.pilot-acceptance-head {
  align-items: flex-start;
}

.pilot-acceptance-filters {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  justify-content: flex-end;
  max-width: 820px;
}

.tenant-filter,
.version-filter,
.acceptance-status-filter,
.owner-filter {
  width: 150px;
}

.dashboard-alert,
.pilot-acceptance-metrics {
  margin-bottom: 18px;
}

.acceptance-table-panel {
  overflow: hidden;
}

.section-head p {
  margin: 6px 0 0;
  color: #64748b;
  font-size: 13px;
}

.pilot-acceptance-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 10px;
  align-items: center;
}

.detail-title {
  margin: 18px 0 10px;
  color: #111827;
  font-size: 15px;
  font-weight: 700;
}

.suggestion-list {
  margin: 0;
  padding-left: 18px;
  color: #374151;
  line-height: 1.8;
}

.acceptance-status-form {
  display: grid;
  gap: 2px;
}

.checklist-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
}

.regression-checklist-table {
  width: 100%;
}

.checklist-edit-form {
  display: grid;
  grid-template-columns: 140px minmax(180px, 1fr) 140px auto;
  gap: 8px;
  margin-top: 12px;
  align-items: center;
}

@media (max-width: 900px) {
  .pilot-acceptance-filters {
    justify-content: flex-start;
  }

  .tenant-filter,
  .version-filter,
  .acceptance-status-filter,
  .owner-filter {
    width: 100%;
  }

  .pilot-acceptance-actions {
    align-items: flex-start;
  }

  .acceptance-status-form {
    display: block;
  }

  .regression-checklist-table {
    overflow-x: auto;
  }

  .checklist-edit-form {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
