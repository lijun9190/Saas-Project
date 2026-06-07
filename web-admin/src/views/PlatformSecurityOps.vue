<template>
  <section class="security-ops-page" v-loading="loading">
    <div class="page-head security-ops-head">
      <div>
        <p class="eyebrow">平台管理后台</p>
        <h1>安全运维</h1>
      </div>
      <div class="security-actions">
        <el-select
          v-model="moduleFilter"
          clearable
          size="small"
          placeholder="安全模块"
          class="module-filter"
        >
          <el-option
            v-for="item in securityModuleOptions"
            :key="item.value"
            :label="item.label"
            :value="item.value"
          />
        </el-select>
        <el-button type="primary" size="small" icon="el-icon-refresh" @click="refreshSummary">刷新</el-button>
      </div>
    </div>

    <div class="metric-grid security-metrics">
      <div class="metric"><span>系统健康</span><strong>{{ healthOverallLevel }}</strong></div>
      <div class="metric"><span>活动异常事件</span><strong>{{ totalEventCount }}</strong></div>
      <div class="metric"><span>任务失败</span><strong>{{ taskFailureCount }}</strong></div>
      <div class="metric"><span>容量关注租户</span><strong>{{ attentionCapacityCount }}</strong></div>
      <div class="metric"><span>高风险安全事件</span><strong>{{ highRiskSecurityCount }}</strong></div>
    </div>

    <div class="section-panel health-panel">
      <div class="section-head">
        <div>
          <h2>系统健康</h2>
          <p>平台健康检查只展示模块状态、最近时间和处理建议。</p>
        </div>
      </div>
      <el-table :data="healthItems" size="small" border empty-text="暂无健康检查摘要">
        <el-table-column prop="module" label="模块" min-width="150" />
        <el-table-column label="等级" min-width="110">
          <template slot-scope="{ row }">
            <el-tag size="mini" :type="healthTagType(row.level)">{{ row.level || '待核对' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="summary" label="摘要" min-width="220" />
        <el-table-column prop="lastSeenAt" label="最近时间" min-width="150">
          <template slot-scope="{ row }">{{ row.lastSeenAt || row.checkedAt || '-' }}</template>
        </el-table-column>
        <el-table-column prop="suggestedAction" label="建议动作" min-width="220" />
      </el-table>
    </div>

    <div class="section-panel">
      <div class="section-head">
        <div>
          <h2>活动异常事件</h2>
          <p>包含自动化、导出、初始化和文件清理等任务失败聚合，不展开失败原文。</p>
        </div>
      </div>
      <el-table :data="summary.events" size="small" border empty-text="暂无活动异常事件">
        <el-table-column prop="tenantId" label="租户ID" width="90" />
        <el-table-column prop="module" label="模块" min-width="150">
          <template slot-scope="{ row }">{{ eventModuleLabel(row.module) }}</template>
        </el-table-column>
        <el-table-column label="严重级别" min-width="110">
          <template slot-scope="{ row }">
            <el-tag size="mini" :type="severityTagType(row.severity)">
              {{ row.severityLabel || severityLabel(row.severity) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" min-width="110">
          <template slot-scope="{ row }">{{ row.statusLabel || eventStatusLabel(row.status) }}</template>
        </el-table-column>
        <el-table-column prop="eventCount" label="事件数" width="100" />
        <el-table-column prop="occurrenceCount" label="发生次数" width="110" />
        <el-table-column prop="trend" label="趋势" min-width="110">
          <template slot-scope="{ row }">{{ trendLabel(row.trend) }}</template>
        </el-table-column>
        <el-table-column prop="latestAt" label="最近时间" min-width="150" />
        <el-table-column prop="suggestedAction" label="建议动作" min-width="240" />
      </el-table>
    </div>

    <div class="section-panel">
      <div class="section-head">
        <div>
          <h2>容量限额</h2>
          <p>容量摘要只展示租户编号、聚合数量、使用百分比和处理建议。</p>
        </div>
      </div>
      <el-table :data="summary.capacity" size="small" border empty-text="暂无容量摘要">
        <el-table-column prop="tenantId" label="租户ID" width="90" />
        <el-table-column label="容量等级" min-width="110">
          <template slot-scope="{ row }">
            <el-tag size="mini" :type="capacityTagType(row.capacityLevel)">
              {{ capacityLevelLabel(row.capacityLevel) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="attachmentCount" label="附件数" width="100" />
        <el-table-column prop="attachmentStorageBytes" label="附件容量" min-width="120">
          <template slot-scope="{ row }">{{ byteText(row.attachmentStorageBytes) }}</template>
        </el-table-column>
        <el-table-column prop="attachmentUsagePercent" label="使用率" min-width="100">
          <template slot-scope="{ row }">{{ percentText(row.attachmentUsagePercent) }}</template>
        </el-table-column>
        <el-table-column prop="activeMemberCount" label="成员" width="90" />
        <el-table-column prop="customerCount" label="客户" width="90" />
        <el-table-column prop="reportExportCount" label="导出" width="90" />
        <el-table-column prop="automationExecutionCount" label="自动化" width="100" />
        <el-table-column prop="opsEventCount" label="异常" width="90" />
        <el-table-column label="建议动作" min-width="260">
          <template slot-scope="{ row }">{{ actionText(row.suggestedActions || row.suggestedAction) }}</template>
        </el-table-column>
      </el-table>
    </div>

    <div class="section-panel">
      <div class="section-head">
        <div>
          <h2>安全运营</h2>
          <p>高风险登录、越权访问失败、敏感导出、配置变更和平台管理员操作只展示聚合趋势。</p>
        </div>
      </div>
      <el-table :data="visibleSecurityRows" size="small" border empty-text="暂无安全运营摘要">
        <el-table-column prop="moduleLabel" label="安全模块" min-width="160">
          <template slot-scope="{ row }">{{ row.moduleLabel || securityModuleLabel(row.module) }}</template>
        </el-table-column>
        <el-table-column prop="tenantId" label="租户ID" width="90">
          <template slot-scope="{ row }">{{ row.tenantId || '平台' }}</template>
        </el-table-column>
        <el-table-column label="风险级别" min-width="110">
          <template slot-scope="{ row }">
            <el-tag size="mini" :type="riskTagType(row.riskLevel)">
              {{ row.riskLabel || riskLevelLabel(row.riskLevel) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="eventCount" label="事件数" width="100" />
        <el-table-column prop="trend" label="趋势" min-width="110">
          <template slot-scope="{ row }">{{ trendLabel(row.trend) }}</template>
        </el-table-column>
        <el-table-column prop="latestAt" label="最近时间" min-width="150" />
        <el-table-column prop="suggestedAction" label="建议动作" min-width="260" />
      </el-table>
    </div>
  </section>
</template>

<script>
import { fetchPlatformSecurityOpsSummary } from '../api/platform'

// 构造安全运维空汇总，保证页面在接口返回空值时仍可稳定渲染。
const emptySummary = () => ({
  health: {
    overallLevel: '待核对',
    items: []
  },
  events: [],
  capacity: [],
  security: []
})

export default {
  name: 'PlatformSecurityOps',
  // 初始化页面筛选状态、汇总数据和安全模块选项。
  data() {
    return {
      loading: false,
      moduleFilter: '',
      summary: emptySummary(),
      securityModuleOptions: [
        { value: 'high_risk_login', label: '高风险登录' },
        { value: 'access_denied', label: '越权访问失败' },
        { value: 'sensitive_export', label: '敏感导出' },
        { value: 'config_change', label: '配置变更' },
        { value: 'platform_admin', label: '平台管理员操作' }
      ]
    }
  },
  computed: {
    // 健康检查整体等级用于顶部指标快速判断平台是否可交付。
    healthOverallLevel() {
      return this.summary.health && this.summary.health.overallLevel
        ? this.summary.health.overallLevel
        : '待核对'
    },
    // 健康项统一做数组兜底，避免接口异常时表格出现非数组渲染错误。
    healthItems() {
      const items = this.summary.health && this.summary.health.items
      return Array.isArray(items) ? items : []
    },
    // 活动异常事件数按聚合行求和，只代表事件桶数量，不展示原始失败内容。
    totalEventCount() {
      return this.summary.events.reduce((total, row) => total + Number(row.eventCount || 0), 0)
    },
    // 任务失败指标按异常事件发生次数求和，供平台快速识别后台任务压力。
    taskFailureCount() {
      return this.summary.events.reduce((total, row) => total + Number(row.occurrenceCount || row.eventCount || 0), 0)
    },
    // 容量关注租户统计非正常容量等级的租户数量。
    attentionCapacityCount() {
      return this.summary.capacity.filter(row => row.capacityLevel && row.capacityLevel !== 'normal').length
    },
    // 安全高风险事件数按风险等级聚合，避免展示审计明细。
    highRiskSecurityCount() {
      return this.summary.security
        .filter(row => row.riskLevel === 'high')
        .reduce((total, row) => total + Number(row.eventCount || 0), 0)
    },
    // 安全运营列表支持按模块筛选，筛选只作用于前端聚合行。
    visibleSecurityRows() {
      if (!this.moduleFilter) {
        return this.summary.security
      }
      return this.summary.security.filter(row => row.module === this.moduleFilter)
    }
  },
  // 页面进入时立即加载一次只读运维汇总。
  created() {
    this.loadSummary()
  },
  methods: {
    // 加载平台安全运维汇总，接口只返回平台可见的聚合摘要。
    async loadSummary() {
      this.loading = true
      try {
        const response = await fetchPlatformSecurityOpsSummary()
        const payload = response.data.data || {}
        this.summary = {
          ...emptySummary(),
          ...payload,
          health: {
            ...emptySummary().health,
            ...(payload.health || {}),
            items: this.normalizeRows(payload.health && payload.health.items)
          },
          events: this.normalizeRows(payload.events),
          capacity: this.normalizeRows(payload.capacity),
          security: this.normalizeRows(payload.security)
        }
      } finally {
        this.loading = false
      }
    },
    // 刷新当前汇总数据，不触发任何处置或外部动作。
    async refreshSummary() {
      await this.loadSummary()
    },
    // 将后端可能返回的空值统一转换为空数组，保证表格稳定。
    normalizeRows(rows) {
      return Array.isArray(rows) ? rows : []
    },
    // 将健康等级映射为 Element UI 标签类型，突出关注和异常状态。
    healthTagType(level) {
      if (level === '异常') {
        return 'danger'
      }
      if (level === '关注') {
        return 'warning'
      }
      return 'success'
    },
    // 将异常严重级别编码转换为页面展示文案。
    severityLabel(severity) {
      return {
        critical: '严重',
        warning: '关注',
        info: '提示'
      }[severity] || '待核对'
    },
    // 将异常严重级别映射为标签类型，便于平台快速识别优先级。
    severityTagType(severity) {
      if (severity === 'critical') {
        return 'danger'
      }
      if (severity === 'warning') {
        return 'warning'
      }
      return 'info'
    },
    // 将异常事件处理状态编码转换为页面展示文案。
    eventStatusLabel(status) {
      return {
        pending: '待处理',
        processing: '处理中'
      }[status] || '待核对'
    },
    // 将异常事件来源模块编码转换为业务模块名称。
    eventModuleLabel(module) {
      return {
        automation: '自动化任务',
        report_export: '报表导出',
        tenant_initialization: '租户初始化',
        file_cleanup: '文件清理'
      }[module] || module || '-'
    },
    // 将容量等级编码转换为页面展示文案。
    capacityLevelLabel(level) {
      return {
        abnormal: '异常',
        attention: '关注',
        normal: '正常'
      }[level] || '待核对'
    },
    // 将容量等级映射为标签类型，突出容量异常和关注状态。
    capacityTagType(level) {
      if (level === 'abnormal') {
        return 'danger'
      }
      if (level === 'attention') {
        return 'warning'
      }
      return 'success'
    },
    // 将安全运营模块编码转换为可读名称，未知模块保留原编码便于排查。
    securityModuleLabel(module) {
      const item = this.securityModuleOptions.find(option => option.value === module)
      return item ? item.label : module || '-'
    },
    // 将风险等级编码转换为页面展示文案。
    riskLevelLabel(level) {
      return {
        high: '高风险',
        medium: '中风险',
        normal: '正常'
      }[level] || '待核对'
    },
    // 将风险等级映射为标签类型，突出高风险安全事件。
    riskTagType(level) {
      if (level === 'high') {
        return 'danger'
      }
      if (level === 'medium') {
        return 'warning'
      }
      return 'success'
    },
    // 将趋势编码转换为页面展示文案，默认按平稳处理。
    trendLabel(trend) {
      return {
        increasing: '上升',
        active: '活跃'
      }[trend] || '平稳'
    },
    // 将建议动作数组合并为短文本，避免表格直接展示结构化数组。
    actionText(actions) {
      if (Array.isArray(actions)) {
        return actions.join('；')
      }
      return actions || '-'
    },
    // 格式化容量百分比，空值按 0% 展示。
    percentText(value) {
      return `${Number(value || 0)}%`
    },
    // 格式化附件容量字节数，只做单位换算，不暴露存储路径。
    byteText(value) {
      const bytes = Number(value || 0)
      if (bytes >= 1024 * 1024 * 1024) {
        return `${Math.round(bytes / 1024 / 1024 / 102.4) / 10} GB`
      }
      if (bytes >= 1024 * 1024) {
        return `${Math.round(bytes / 1024 / 102.4) / 10} MB`
      }
      if (bytes >= 1024) {
        return `${Math.round(bytes / 102.4) / 10} KB`
      }
      return `${bytes} B`
    }
  }
}
</script>

<style scoped>
.security-ops-page {
  color: #111827;
}

.security-ops-head {
  align-items: flex-start;
}

.security-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  justify-content: flex-end;
}

.module-filter {
  width: 180px;
}

.security-metrics {
  margin-bottom: 18px;
}

.section-head p {
  margin: 6px 0 0;
  color: #64748b;
  font-size: 13px;
}

.health-panel {
  border-color: #bfdbfe;
  background: #f8fbff;
}

@media (max-width: 900px) {
  .security-ops-head {
    gap: 12px;
  }

  .security-actions {
    justify-content: flex-start;
    width: 100%;
  }
}
</style>
