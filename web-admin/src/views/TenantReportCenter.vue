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
          <el-checkbox v-model="viewForm.shared">共享</el-checkbox>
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
            <span>{{ view.shared ? '共享' : '个人' }}</span>
            <strong>{{ view.viewName }}</strong>
          </button>
          <div class="view-actions">
            <el-button type="text" size="mini" @click="renameReportView(view)">重命名</el-button>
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
          <strong>{{ metricValue(metric) }}</strong>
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
              {{ row.stage || row.contractStatus || row.ticketStatus || row.visitStatus || '-' }}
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
          <div v-for="task in exportTasks" :key="task.createdAt + task.reportType" class="export-task-row">
            <span>{{ task.reportType || '报表' }}</span>
            <strong>{{ exportTaskStatus(task.status) }}</strong>
            <em>{{ task.filename || task.errorMessage || task.scopeDescription || '-' }}</em>
          </div>
        </div>
        <el-empty v-else description="暂无导出记录" />
      </section>
    </div>
  </section>
</template>

<script>
import {
  deleteTenantReportView,
  exportTenantReport,
  fetchTenantCurrent,
  fetchTenantReportCenter,
  fetchTenantReportExportTasks,
  fetchTenantReportViews,
  saveTenantReportView,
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
      activeReportType: 'sales',
      reportData: {},
      exportTasks: [],
      reportViews: [],
      currentUserId: null,
      currentRoleCode: '',
      viewForm: {
        viewName: '',
        shared: false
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
        { value: 'visit', label: '拜访与跟进' }
      ]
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
      return this.reportData.detailRows || []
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
      return ['customerName', 'name', 'contractName', 'title', 'stage', 'contractStatus', 'ticketStatus', 'visitStatus', 'ownerUserId', 'amountCent']
    },
    metricDefinitions() {
      return this.metricCards.map(metric => `${metric.displayName || metric.metricCode}=${metric.calculationRule || '按当前报表口径计算'}`)
    },
    currentFieldConfig() {
      return { visibleFields: this.exportFields }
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
          sortConfig: {
            sortField: this.filters.sortField,
            sortDirection: this.filters.sortDirection
          },
          fieldConfig: this.currentFieldConfig,
          shared: this.viewForm.shared
        })
        this.viewForm.viewName = ''
        this.viewForm.shared = false
        await this.loadReportViews()
      } finally {
        this.viewLoading = false
      }
    },
    // 应用视图时只还原筛选和报表类型，指标与明细重新通过报表中心接口实时查询。
    applyReportView(view) {
      if (!view || view.disabled) {
        return
      }
      this.activeReportType = view.reportType || this.activeReportType
      this.filters = {
        ...this.filters,
        ...this.parseReportViewConfig(view.filterConfig)
      }
      this.loadReportCenter()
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
        this.downloadExportContent(result)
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
    metricValue(metric) {
      if (metric.ratePercent !== undefined) {
        return `${metric.ratePercent}%`
      }
      if (metric.amountCent !== undefined) {
        return this.formatMoney(metric.amountCent)
      }
      return metric.count || metric.riskCount || metric.plannedCount || metric.taskCount || 0
    },
    distributionLabel(row) {
      return row.stage || row.healthStatus || row.contractStatus || row.ticketStatus || row.visitStatus || row.name || '未分类'
    },
    // 指标卡钻取只切换当前明细上下文，明细数据仍来自后端权限过滤后的 detailRows。
    openMetricDrill(metric) {
      this.drillContext = {
        sourceType: 'metric',
        title: metric.displayName || metric.metricCode || '指标明细',
        drillReason: metric.metricCode || ''
      }
    },
    // 分布行钻取保留分布维度，帮助管理者确认当前明细列表对应的筛选来源。
    openDistributionDrill(row) {
      this.drillContext = {
        sourceType: 'distribution',
        title: this.distributionLabel(row),
        drillReason: row.stage || row.healthStatus || row.contractStatus || row.ticketStatus || row.visitStatus || row.name || ''
      }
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

  .view-save .el-input {
    width: 100%;
  }
}
</style>
