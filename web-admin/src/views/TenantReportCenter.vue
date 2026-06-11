<template>
  <section class="tenant-report-center">
    <div class="page-header report-center-header">
      <div>
        <h1>报表中心</h1>
        <p>销售漏斗、客户健康、续约风险、合同回款、工单 SLA、拜访覆盖率和跟进完成率</p>
      </div>
      <div class="header-actions">
        <el-button icon="el-icon-download" type="primary" :loading="exporting" @click="exportReportCenter">导出</el-button>
        <el-button icon="el-icon-refresh" :loading="loading" @click="loadReportCenter">刷新</el-button>
      </div>
    </div>

    <section class="filter-panel">
      <el-form inline size="small">
        <el-form-item label="报表">
          <el-select v-model="activeReportType" @change="loadReportCenter">
            <el-option v-for="item in reportTypes" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="时间">
          <el-select v-model="filters.rangeType">
            <el-option label="本月" value="month" />
            <el-option label="本季度" value="quarter" />
            <el-option label="自定义" value="custom" />
          </el-select>
        </el-form-item>
        <el-form-item label="负责人">
          <tenant-member-select v-model="filters.ownerUserId" placeholder="请选择负责人" />
        </el-form-item>
        <el-form-item label="部门">
          <tenant-department-select v-model="filters.departmentId" placeholder="请选择部门" />
        </el-form-item>
        <el-form-item label="健康">
          <el-select v-model="filters.healthLevel" clearable placeholder="全部">
            <el-option label="健康" value="healthy" />
            <el-option label="风险" value="risk" />
            <el-option label="关注" value="warning" />
          </el-select>
        </el-form-item>
        <el-form-item label="商机阶段">
          <el-select v-model="filters.opportunityStage" clearable placeholder="全部">
            <el-option label="需求确认" value="qualified" />
            <el-option label="方案报价" value="proposal" />
            <el-option label="赢单" value="won" />
          </el-select>
        </el-form-item>
        <el-form-item label="合同状态">
          <el-select v-model="filters.contractStatus" clearable placeholder="全部">
            <el-option label="生效" value="active" />
            <el-option label="待审批" value="pending" />
            <el-option label="已终止" value="terminated" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" icon="el-icon-search" @click="loadReportCenter">筛选</el-button>
          <el-button icon="el-icon-refresh-left" @click="resetFilters">重置</el-button>
        </el-form-item>
      </el-form>
      <div class="view-toolbar">
        <div class="view-save">
          <el-input v-model.trim="viewForm.viewName" size="small" placeholder="保存为视图" />
          <el-select v-model="viewForm.shareScope" size="small" class="view-scope-select" placeholder="范围">
            <el-option label="个人" value="private" />
            <el-option label="团队" value="team" />
            <el-option label="全租户" value="tenant" />
          </el-select>
          <el-checkbox v-model="viewForm.defaultView">默认</el-checkbox>
          <el-button size="small" icon="el-icon-folder-add" :loading="viewLoading" @click="saveCurrentReportView">保存视图</el-button>
        </div>
        <el-dropdown trigger="click" @command="applyReportView">
          <el-button size="small" icon="el-icon-view">加载视图</el-button>
          <el-dropdown-menu slot="dropdown" class="report-view-menu">
            <el-dropdown-item disabled>我的视图</el-dropdown-item>
            <el-dropdown-item v-for="view in myReportViews" :key="'mine-' + view.id" :command="view">
              {{ view.viewName }}
            </el-dropdown-item>
            <el-dropdown-item divided disabled>共享视图</el-dropdown-item>
            <el-dropdown-item v-for="view in sharedReportViews" :key="'shared-' + view.id" :command="view">
              {{ view.viewName }}
            </el-dropdown-item>
          </el-dropdown-menu>
        </el-dropdown>
      </div>
      <div v-if="reportViews.length" class="view-list">
        <div v-for="view in reportViews" :key="view.id" class="view-row">
          <button type="button" @click="applyReportView(view)">
            <span>{{ shareScopeLabel(view) }}</span>
            <strong>{{ view.viewName }}</strong>
            <em v-if="view.defaultView">默认</em>
          </button>
          <div class="view-actions">
            <el-button type="text" size="mini" @click="renameReportView(view)">重命名</el-button>
            <el-button type="text" size="mini" @click="setDefaultReportView(view)">默认</el-button>
            <el-button type="text" size="mini" @click="copyReportView(view)">复制</el-button>
            <el-button type="text" size="mini" @click="deleteReportView(view)">删除</el-button>
          </div>
        </div>
      </div>
      <el-alert
        v-if="viewErrorMessage"
        class="view-error"
        :title="viewErrorMessage"
        type="warning"
        show-icon
        :closable="false"
      />
    </section>

    <el-alert
      v-if="errorMessage"
      class="report-state"
      :title="errorMessage"
      type="error"
      show-icon
      :closable="false"
    />

    <el-alert
      v-if="exportErrorMessage"
      class="report-state"
      :title="exportErrorMessage"
      type="warning"
      show-icon
      :closable="false"
    />

    <div v-loading="loading" class="report-center-grid">
      <section class="metric-strip">
        <button
          v-for="metric in metricCards"
          :key="metric.metricCode"
          class="metric-cell"
          type="button"
          @click="openMetricDrill(metric)"
        >
          <span>{{ metric.displayName }}</span>
          <strong>{{ formatMetricValue(metric) }}</strong>
          <small>{{ metric.calculationRule }}</small>
        </button>
        <el-empty v-if="!metricCards.length && !loading" description="暂无报表指标" />
      </section>

      <section class="report-panel">
        <div class="panel-head">
          <h2>趋势</h2>
          <span>{{ normalizedFilterText }}</span>
        </div>
        <div v-if="trendRows.length" class="trend-list">
          <div v-for="row in trendRows" :key="row.bucket || row.name" class="trend-row">
            <span>{{ row.bucket || row.name }}</span>
            <strong>{{ row.value || row.count || row.amountCent || 0 }}</strong>
          </div>
        </div>
        <el-empty v-else description="暂无趋势数据" />
      </section>

      <section class="report-panel">
        <div class="panel-head">
          <h2>分布</h2>
          <span>{{ activeReportLabel }}</span>
        </div>
        <div v-if="distributionRows.length" class="distribution-list">
          <button
            v-for="(row, index) in distributionRows"
            :key="index"
            class="distribution-row"
            type="button"
            @click="openDistributionDrill(row)"
          >
            <span>{{ distributionLabel(row) }}</span>
            <strong>{{ row.count || 0 }}</strong>
            <em v-if="row.amountCent">{{ formatMoney(row.amountCent) }}</em>
          </button>
        </div>
        <el-empty v-else description="暂无分布数据" />
      </section>

      <section class="report-panel detail-panel">
        <div class="panel-head">
          <h2>明细</h2>
          <span>{{ drillContextText }}</span>
        </div>
        <el-table :data="detailRows" size="small" border empty-text="暂无报表明细">
          <el-table-column prop="name" label="名称" min-width="150">
            <template slot-scope="{ row }">{{ row.name || row.contractName || row.title || row.id }}</template>
          </el-table-column>
          <el-table-column prop="stage" label="阶段/状态" min-width="120">
            <template slot-scope="{ row }">
              {{ row.stage || row.status || row.contractStatus || row.ticketStatus || row.visitStatus || '-' }}
            </template>
          </el-table-column>
          <el-table-column prop="amountCent" label="金额" width="120">
            <template slot-scope="{ row }">{{ detailAmountText(row) }}</template>
          </el-table-column>
          <el-table-column prop="ownerUserId" label="负责人" width="100" />
          <el-table-column label="操作" width="96" fixed="right">
            <template slot-scope="{ row }">
              <el-button type="text" size="mini" @click="openDetailRow(row)">查看</el-button>
            </template>
          </el-table-column>
        </el-table>
      </section>

      <section class="report-panel export-panel">
        <div class="panel-head">
          <h2>最近导出</h2>
          <el-button type="text" size="mini" :loading="exportTasksLoading" @click="loadExportTasks">刷新记录</el-button>
        </div>
        <div v-if="exportTasks.length" class="export-task-list">
          <div v-for="task in exportTasks" :key="task.taskId || task.createdAt + task.reportType" class="export-task-row">
            <span>{{ task.reportType || '报表' }}</span>
            <strong>{{ exportTaskStatus(task.status) }}</strong>
            <em>{{ task.errorMessage || task.filename || task.scopeDescription || '-' }}</em>
            <small>{{ exportTaskExpireText(task) }}</small>
            <el-button
              type="text"
              size="mini"
              :disabled="task.status !== 'success' || task.expired || task.downloadStatus === 'expired'"
              @click="downloadReportExportTask(task)"
            >下载</el-button>
          </div>
        </div>
        <el-empty v-else description="暂无导出记录" />
      </section>
    </div>
  </section>
</template>

<script>
import {
  copyTenantReportView,
  deleteTenantReportView,
  downloadTenantReportExportTask,
  exportTenantReport,
  fetchTenantCurrent,
  fetchTenantReportCenter,
  fetchTenantReportDrillDetail,
  fetchTenantReportExportTasks,
  fetchTenantReportViewDetail,
  fetchTenantReportViews,
  saveTenantReportView,
  setTenantReportViewDefault,
  updateTenantReportView
} from '../api/tenant'
import TenantMemberSelect from '../components/crm/TenantMemberSelect.vue'
import TenantDepartmentSelect from '../components/crm/TenantDepartmentSelect.vue'

export default {
  name: 'TenantReportCenter',
  components: {
    TenantMemberSelect,
    TenantDepartmentSelect
  },
  data() {
    return {
      loading: false,
      exporting: false,
      exportTasksLoading: false,
      viewLoading: false,
      errorMessage: '',
      exportErrorMessage: '',
      viewErrorMessage: '',
      defaultViewApplied: false,
      activeReportType: 'sales',
      reportData: {},
      drillData: null,
      drillLoading: false,
      exportTasks: [],
      reportViews: [],
      currentUserId: null,
      currentRoleCode: '',
      viewForm: {
        viewName: '',
        shareScope: 'private',
        defaultView: false
      },
      drillContext: {
        sourceType: '',
        title: '',
        drillReason: ''
      },
      filters: {
        rangeType: 'month',
        ownerUserId: '',
        departmentId: '',
        healthLevel: '',
        opportunityStage: '',
        contractStatus: '',
        sortField: 'createdAt',
        sortDirection: 'desc'
      },
      reportTypes: [
        { value: 'sales', label: '销售漏斗' },
        { value: 'customer_success', label: '客户健康与续约风险' },
        { value: 'contract', label: '合同回款' },
        { value: 'ticket', label: '工单 SLA' },
        { value: 'visit', label: '拜访与跟进' },
        { value: 'sales_process', label: '销售过程' }
      ],
      salesProcessMetricCodes: [
        'stage_stay_duration',
        'activity_completion_rate',
        'lead_response_duration',
        'quote_approval_rate',
        'renewal_progress_rate'
      ],
      salesProcessDetailTypes: {
        stage_stay_duration: 'stage_stay',
        activity_completion_rate: 'activity_completion',
        lead_response_duration: 'lead_response',
        quote_approval_rate: 'quote_approval',
        renewal_progress_rate: 'renewal_progress'
      }
    }
  },
  computed: {
    metricCards() {
      return this.reportData.metricCards || []
    },
    trendRows() {
      return this.reportData.trendRows || []
    },
    distributionRows() {
      return this.reportData.distributionRows || []
    },
    detailRows() {
      return this.drillData ? (this.drillData.rows || []) : (this.reportData.detailRows || [])
    },
    activeReportLabel() {
      const current = this.reportTypes.find(item => item.value === this.activeReportType)
      return current ? current.label : '报表'
    },
    normalizedFilterText() {
      const filters = this.reportData.filters || {}
      return `${filters.startDate || '-'} 至 ${filters.endDate || '-'}`
    },
    drillContextText() {
      if (!this.drillContext.title) {
        return `${this.detailRows.length} 条`
      }
      return `${this.drillContext.title} · ${this.detailRows.length} 条`
    },
    exportFields() {
      return [
        'customerName', 'name', 'contractName', 'title', 'stage', 'status', 'contractStatus', 'ticketStatus',
        'visitStatus', 'ownerUserId', 'amountCent', 'stayDays', 'avgStayDays', 'responseMinutes',
        'avgResponseMinutes', 'ratePercent', 'completedCount', 'respondedCount', 'confirmedCount',
        'progressedCount'
      ]
    },
    metricDefinitions() {
      return this.metricCards.map(metric => `${metric.displayName || metric.metricCode}=${metric.calculationRule || '按当前报表口径计算'}`)
    },
    currentFieldConfig() {
      return { visibleFields: this.exportFields }
    },
    currentDimensionConfig() {
      return {
        rangeType: this.filters.rangeType,
        ownerUserId: this.filters.ownerUserId,
        departmentId: this.filters.departmentId
      }
    },
    currentMetricConfig() {
      const metricCodes = this.metricCards.map(metric => metric.metricCode).filter(Boolean)
      return { metricCodes: this.activeReportType === 'sales_process' ? this.salesProcessMetricCodes : metricCodes }
    },
    currentColumnConfig() {
      return { columns: this.exportFields }
    },
    myReportViews() {
      return this.reportViews.filter(view => String(view.userId) === String(this.currentUserId))
    },
    sharedReportViews() {
      return this.reportViews.filter(view => view.shared && String(view.userId) !== String(this.currentUserId))
    }
  },
  created() {
    this.loadCurrentTenantUser()
    this.loadReportCenter()
    this.loadExportTasks()
    this.loadReportViews()
  },
  methods: {
    // 加载当前用户身份摘要，前端仅用于按钮可用性提示，真实权限仍由后端校验。
    async loadCurrentTenantUser() {
      try {
        const response = await fetchTenantCurrent()
        const data = response.data.data || {}
        this.currentUserId = data.userId || data.currentUserId || (data.user || {}).id || null
        this.currentRoleCode = data.roleCode || (data.member || {}).roleCode || ''
      } catch (error) {
        this.currentUserId = null
        this.currentRoleCode = ''
      }
    },
    // 加载统一报表中心数据，租户、权限和字段白名单都由后端执行。
    async loadReportCenter() {
      this.loading = true
      this.errorMessage = ''
      try {
        const response = await fetchTenantReportCenter(this.activeReportType, this.filters)
        this.reportData = response.data.data || {}
        this.drillData = null
        this.drillContext = { sourceType: '', title: '', drillReason: '' }
      } catch (error) {
        this.reportData = {}
        this.errorMessage = '报表中心加载失败，请稍后重试'
      } finally {
        this.loading = false
      }
    },
    // 加载最近导出任务，普通成员和管理员的可见范围由后端按登录态控制。
    async loadExportTasks() {
      this.exportTasksLoading = true
      try {
        const response = await fetchTenantReportExportTasks()
        this.exportTasks = response.data.data || []
      } catch (error) {
        this.exportTasks = []
      } finally {
        this.exportTasksLoading = false
      }
    },
    // 加载个人视图和团队共享视图，后端会按租户和登录人过滤可见范围。
    async loadReportViews() {
      this.viewLoading = true
      try {
        const response = await fetchTenantReportViews()
        this.reportViews = response.data.data || []
        if (!this.defaultViewApplied) {
          this.defaultViewApplied = true
          await this.loadDefaultReportView()
        }
      } catch (error) {
        this.reportViews = []
      } finally {
        this.viewLoading = false
      }
    },
    // 保存当前筛选和字段偏好，不提交报表明细、指标卡或趋势结果。
    async saveCurrentReportView() {
      if (!this.viewForm.viewName) {
        this.viewErrorMessage = '请填写视图名称'
        return
      }
      this.viewLoading = true
      try {
        await saveTenantReportView({
          viewName: this.viewForm.viewName,
          reportType: this.activeReportType,
          chartType: 'center',
          filterConfig: { ...this.filters },
          dimensionConfig: this.currentDimensionConfig,
          metricConfig: this.currentMetricConfig,
          sortConfig: {
            sortField: this.filters.sortField,
            sortDirection: this.filters.sortDirection
          },
          fieldConfig: this.currentFieldConfig,
          columnConfig: this.currentColumnConfig,
          shareScope: this.viewForm.shareScope,
          defaultView: this.viewForm.defaultView
        })
        this.viewForm.viewName = ''
        this.viewForm.shareScope = 'private'
        this.viewForm.defaultView = false
        await this.loadReportViews()
      } finally {
        this.viewLoading = false
      }
    },
    // 应用视图时只还原筛选和报表类型，指标与明细重新通过报表中心接口实时查询。
    async applyReportView(view) {
      if (!view || view.disabled) {
        return
      }
      const detail = await this.loadReportViewDetail(view)
      this.activeReportType = detail.reportType || this.activeReportType
      this.filters = {
        ...this.filters,
        ...this.parseReportViewConfig(detail.filterConfig)
      }
      this.loadReportCenter()
    },
    // 首次加载后自动应用当前报表类型的默认视图，默认视图只还原配置不复用旧结果。
    async loadDefaultReportView() {
      const defaultView = this.reportViews.find(view => view.defaultView && view.reportType === this.activeReportType)
      if (defaultView) {
        await this.applyReportView(defaultView)
      }
    },
    // 加载视图详情，避免列表摘要字段缺失导致应用视图配置不完整。
    async loadReportViewDetail(view) {
      const response = await fetchTenantReportViewDetail(view.id)
      return response.data.data || view
    },
    // 重命名共享视图前做前端提示，真实越权仍以后端 AccessDenied 为准。
    async renameReportView(view) {
      if (!this.canMaintainReportView(view)) {
        this.viewErrorMessage = '无权修改他人共享视图'
        return
      }
      const nextName = window.prompt('视图名称', view.viewName)
      if (!nextName) {
        return
      }
      await updateTenantReportView(view.id, { viewName: nextName })
      this.viewErrorMessage = ''
      await this.loadReportViews()
    },
    // 将视图设为默认，后端负责清理同用户同报表类型下的旧默认。
    async setDefaultReportView(view) {
      if (!this.canMaintainReportView(view)) {
        this.viewErrorMessage = '无权修改他人共享视图'
        return
      }
      await setTenantReportViewDefault(view.id)
      this.viewErrorMessage = ''
      await this.loadReportViews()
    },
    // 复制视图时默认保存为个人视图，避免误把团队视图再次扩散。
    async copyReportView(view) {
      const nextName = window.prompt('复制为视图名称', `${view.viewName} 副本`)
      if (!nextName) {
        return
      }
      await copyTenantReportView(view.id, {
        viewName: nextName,
        shareScope: 'private'
      })
      this.viewErrorMessage = ''
      await this.loadReportViews()
    },
    // 删除视图前做维护权限提示，避免普通成员误操作他人共享视图。
    async deleteReportView(view) {
      if (!this.canMaintainReportView(view)) {
        this.viewErrorMessage = '无权修改他人共享视图'
        return
      }
      await deleteTenantReportView(view.id)
      this.viewErrorMessage = ''
      await this.loadReportViews()
    },
    canMaintainReportView(view) {
      return String(view.userId) === String(this.currentUserId) ||
        this.currentRoleCode === 'tenant_admin' ||
        this.currentRoleCode === 'tenant_manager'
    },
    shareScopeLabel(view) {
      if (view.shareScope === 'tenant') {
        return '全租户'
      }
      if (view.shareScope === 'team' || view.shared) {
        return '团队'
      }
      return '个人'
    },
    parseReportViewConfig(value) {
      if (!value) {
        return {}
      }
      if (typeof value === 'object') {
        return value
      }
      try {
        return JSON.parse(value)
      } catch (error) {
        return {}
      }
    },
    // 按当前筛选导出报表，前端不提交明细原文，避免绕过后端数据范围和字段脱敏。
    async exportReportCenter() {
      this.exporting = true
      this.exportErrorMessage = ''
      try {
        const response = await exportTenantReport(this.activeReportType, {
          filters: { ...this.filters },
          fields: this.exportFields,
          metricDefinitions: this.metricDefinitions
        })
        const result = response.data.data || {}
        if (result.taskId) {
          const downloaded = await this.downloadReportExportTask(result)
          this.downloadExportContent(downloaded)
        } else {
          this.downloadExportContent(result)
        }
        this.exportTasks = result.task ? [result.task].concat(this.exportTasks) : this.exportTasks
        this.loadExportTasks()
      } catch (error) {
        this.exportErrorMessage = this.safeExportError(error)
      } finally {
        this.exporting = false
      }
    },
    // 将后端返回的 CSV 内容触发浏览器下载，不在页面中展开敏感明细。
    downloadExportContent(result) {
      if (!result || !result.content) {
        return
      }
      const blob = new Blob([result.content], { type: 'text/csv;charset=utf-8;' })
      const link = document.createElement('a')
      link.href = URL.createObjectURL(blob)
      link.download = result.filename || 'tenant-report.csv'
      link.click()
      URL.revokeObjectURL(link.href)
    },
    // 下载已生成的站内导出任务，后端会校验任务归属和过期时间并写入下载审计。
    async downloadReportExportTask(task) {
      if (!task || !task.taskId) {
        return null
      }
      const response = await downloadTenantReportExportTask(task.taskId)
      const downloaded = response.data.data || {}
      task.downloadStatus = downloaded.downloadStatus || task.downloadStatus
      task.downloadedAt = downloaded.downloadedAt || task.downloadedAt
      return downloaded
    },
    // 导出失败只展示业务错误摘要，避免把后端堆栈、路径或凭据暴露给用户。
    safeExportError(error) {
      const message = error && error.response && error.response.data && error.response.data.message
        ? error.response.data.message : '报表导出失败，请缩小筛选范围或稍后重试'
      return String(message)
        .replace(/[A-Za-z]:\\[^，,\s]+/g, '[本地路径已脱敏]')
        .replace(/storageKey\s*=\s*[^，,\s]+/ig, 'storageKey=[已脱敏]')
        .replace(/(token|apiKey|secret|password)\s*=\s*[^，,\s]+/ig, '$1=[已脱敏]')
    },
    // 重置筛选后重新加载当前报表类型，避免保留跨报表无效筛选。
    resetFilters() {
      this.filters = {
        rangeType: 'month',
        ownerUserId: '',
        departmentId: '',
        healthLevel: '',
        opportunityStage: '',
        contractStatus: '',
        sortField: 'createdAt',
        sortDirection: 'desc'
      }
      this.loadReportCenter()
    },
    // 统一格式化指标卡主值，让销售过程指标按天、分钟和百分比展示。
    formatMetricValue(metric) {
      if (metric.avgStayDays !== undefined) {
        return `${metric.avgStayDays}天`
      }
      if (metric.avgResponseMinutes !== undefined) {
        return `${metric.avgResponseMinutes}分钟`
      }
      if (metric.ratePercent !== undefined) {
        return `${metric.ratePercent}%`
      }
      if (metric.amountCent !== undefined) {
        return this.formatMoney(metric.amountCent)
      }
      return metric.count || metric.riskCount || metric.plannedCount || metric.taskCount || 0
    },
    metricValue(metric) {
      return this.formatMetricValue(metric)
    },
    // 将过程指标映射到后端 detailType，指标卡钻取时只返回对应过程明细。
    salesProcessDrillDetailType(metricCode) {
      return this.activeReportType === 'sales_process' ? this.salesProcessDetailTypes[metricCode] : ''
    },
    distributionLabel(row) {
      return row.stage || row.healthStatus || row.contractStatus || row.ticketStatus || row.visitStatus || row.name || '未分类'
    },
    // 指标卡钻取只切换当前明细上下文，明细数据仍来自后端权限过滤后的 detailRows。
    async openMetricDrill(metric) {
      const context = {
        sourceType: 'metric',
        title: metric.displayName || metric.metricCode || '指标明细',
        drillReason: metric.metricCode || '',
        metricCode: metric.metricCode || '',
        detailType: this.salesProcessDrillDetailType(metric.metricCode)
      }
      this.drillContext = context
      await this.loadDrillDetail(context)
    },
    // 分布行钻取保留分布维度，帮助管理者确认当前明细列表对应的筛选来源。
    async openDistributionDrill(row) {
      const context = {
        sourceType: 'distribution',
        title: this.distributionLabel(row),
        drillReason: row.stage || row.healthStatus || row.contractStatus || row.ticketStatus || row.visitStatus || row.name || '',
        dimensionKey: this.distributionDimensionKey(row),
        dimensionValue: row.stage || row.healthStatus || row.contractStatus || row.ticketStatus || row.visitStatus || ''
      }
      this.drillContext = context
      await this.loadDrillDetail(context)
    },
    // 加载统一钻取明细，当前筛选和维度上下文都交给后端重新校验。
    async loadDrillDetail(context) {
      this.drillLoading = true
      try {
        const response = await fetchTenantReportDrillDetail(this.activeReportType, {
          ...this.filters,
          metricCode: context.metricCode,
          sourceType: context.sourceType,
          dimensionKey: context.dimensionKey,
          dimensionValue: context.dimensionValue,
          detailType: context.detailType,
          page: 1,
          pageSize: 50
        })
        this.drillData = response.data.data || {}
        this.drillContext = {
          ...context,
          filterConfig: this.drillData.filterConfig || {},
          dimensionContext: this.drillData.dimensionContext || {},
          amountPermissionCode: this.drillData.amountPermissionCode,
          amountVisible: this.drillData.amountVisible
        }
      } finally {
        this.drillLoading = false
      }
    },
    distributionDimensionKey(row) {
      if (row.stage) {
        return 'stage'
      }
      if (row.healthStatus) {
        return 'healthStatus'
      }
      if (row.contractStatus) {
        return 'contractStatus'
      }
      if (row.ticketStatus) {
        return 'ticketStatus'
      }
      if (row.visitStatus) {
        return 'visitStatus'
      }
      return ''
    },
    // 明细跳转复用后端返回的业务路径，页面侧只附带对象和钻取来源，不绕过目标页面鉴权。
    openDetailRow(row) {
      if (!row.path) {
        return
      }
      this.$router.push({
        path: row.path,
        query: {
          objectType: row.objectType,
          objectId: row.objectId,
          detailType: row.detailType,
          drillReason: row.drillReason || this.drillContext.drillReason || ''
        }
      })
    },
    // 金额明细必须带 crm.metrics.amount.view 权限标记；后端未返回金额时前端展示脱敏占位。
    detailAmountText(row) {
      if (row.amountMasked) {
        return row.amountText || '需金额权限'
      }
      if (row.amountPermissionCode === 'crm.metrics.amount.view') {
        return this.formatMoney(row.amountCent)
      }
      if (row.amountCent !== undefined && row.amountCent !== null) {
        return '需金额权限'
      }
      return '-'
    },
    exportTaskStatus(status) {
      if (status === 'success') {
        return '成功'
      }
      if (status === 'failed') {
        return '失败'
      }
      return status || '处理中'
    },
    exportTaskExpireText(task) {
      if (!task || !task.expiresAt) {
        return ''
      }
      return task.expired || task.downloadStatus === 'expired'
        ? '已过期'
        : `有效期至 ${String(task.expiresAt).replace('T', ' ').slice(0, 16)}`
    },
    formatMoney(amountCent) {
      if (amountCent === undefined || amountCent === null || amountCent === '') {
        return '-'
      }
      const amount = Number(amountCent || 0) / 100
      return `${amount.toLocaleString('zh-CN', { maximumFractionDigits: 0 })} 元`
    }
  }
}
</script>

<style scoped>
.tenant-report-center {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.report-center-header {
  align-items: flex-start;
}

.header-actions {
  display: flex;
  gap: 8px;
}

.filter-panel,
.report-panel {
  padding: 16px;
  background: #ffffff;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
}

.filter-panel {
  overflow-x: auto;
}

.view-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 12px;
  padding-top: 12px;
  border-top: 1px solid #f1f5f9;
}

.view-save {
  display: flex;
  align-items: center;
  gap: 8px;
}

.view-save .el-input {
  width: 180px;
}

.view-scope-select {
  width: 112px;
}

.view-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 12px;
}

.view-row {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  min-height: 32px;
  padding: 0 8px;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
  background: #ffffff;
}

.view-row button {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 0;
  font: inherit;
  background: transparent;
  border: 0;
  cursor: pointer;
}

.view-row span {
  color: #64748b;
  font-size: 12px;
}

.view-row strong {
  color: #111827;
  font-size: 13px;
}

.view-row em {
  padding: 1px 5px;
  color: #1d4ed8;
  font-size: 12px;
  font-style: normal;
  background: #dbeafe;
  border-radius: 4px;
}

.view-actions {
  display: flex;
  gap: 4px;
}

.view-error {
  margin-top: 12px;
}

.report-state {
  margin: 0;
}

.report-center-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: 16px;
}

.metric-strip {
  display: grid;
  grid-column: 1 / -1;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.metric-cell {
  width: 100%;
  min-height: 132px;
  padding: 16px;
  text-align: left;
  font: inherit;
  background: #ffffff;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  cursor: pointer;
}

.metric-cell:hover,
.distribution-row:hover {
  border-color: #2563eb;
}

.metric-cell span,
.panel-head span,
.trend-row span,
.distribution-row span,
.metric-cell small {
  color: #64748b;
  font-size: 12px;
}

.metric-cell strong {
  display: block;
  margin: 8px 0;
  color: #111827;
  font-size: 24px;
}

.metric-cell small {
  display: block;
  line-height: 1.45;
}

.panel-head,
.trend-row,
.distribution-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.panel-head {
  margin-bottom: 12px;
}

.panel-head h2 {
  margin: 0;
  color: #111827;
  font-size: 18px;
}

.trend-list,
.distribution-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.trend-row,
.distribution-row {
  padding: 10px 0;
  width: 100%;
  text-align: left;
  font: inherit;
  background: transparent;
  border: 0;
  border-bottom: 1px solid #f1f5f9;
  cursor: pointer;
}

.distribution-row em {
  color: #64748b;
  font-style: normal;
}

.detail-panel {
  grid-column: 1 / -1;
}

.export-panel {
  grid-column: 1 / -1;
}

.export-task-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.export-task-row {
  display: grid;
  grid-template-columns: 160px 80px minmax(0, 1fr);
  gap: 12px;
  align-items: center;
  padding: 10px 0;
  border-bottom: 1px solid #f1f5f9;
}

.export-task-row span,
.export-task-row em {
  color: #64748b;
  font-size: 12px;
}

.export-task-row strong {
  color: #111827;
  font-size: 13px;
}

.export-task-row em {
  overflow: hidden;
  font-style: normal;
  text-overflow: ellipsis;
  white-space: nowrap;
}

@media (max-width: 900px) {
  .report-center-grid,
  .metric-strip {
    grid-template-columns: 1fr;
  }

  .header-actions {
    flex-direction: column;
  }

  .export-task-row {
    grid-template-columns: 1fr;
  }

  .filter-panel :deep(.el-form-item) {
    display: block;
    margin-right: 0;
  }

  .view-toolbar,
  .view-save {
    align-items: stretch;
    flex-direction: column;
  }

  .view-save .el-input,
  .view-scope-select {
    width: 100%;
  }
}
</style>
