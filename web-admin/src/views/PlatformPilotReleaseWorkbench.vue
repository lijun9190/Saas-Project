<template>
  <section class="pilot-release-page" v-loading="loading">
    <div class="page-head pilot-release-head">
      <div>
        <p class="eyebrow">平台管理后台</p>
        <h1>试点发布工作台</h1>
      </div>
      <div class="pilot-release-filters">
        <el-select
          v-model="filters.gateStatusFilter"
          clearable
          size="small"
          placeholder="门禁状态"
          class="gate-status-filter"
        >
          <el-option label="可进入" value="ready" />
          <el-option label="有警告" value="warning" />
          <el-option label="阻塞" value="blocked" />
          <el-option label="未检查" value="unchecked" />
        </el-select>
        <el-input
          v-model.trim="filters.versionNoFilter"
          size="small"
          placeholder="当前版本"
          class="version-filter"
          clearable
        />
        <el-input-number
          v-model="filters.operatorUserId"
          size="small"
          :min="1"
          controls-position="right"
          placeholder="运营负责人ID"
          class="operator-filter"
        />
        <el-select
          v-model="filters.pilotStatusFilter"
          clearable
          size="small"
          placeholder="试点状态"
          class="pilot-status-filter"
        >
          <el-option label="待准入" value="pending_gate" />
          <el-option label="试点中" value="trial" />
          <el-option label="阻塞中" value="blocked" />
          <el-option label="待复验" value="pending_review" />
          <el-option label="已通过" value="accepted" />
        </el-select>
        <el-button type="primary" size="small" icon="el-icon-search" @click="loadWorkbench">查询</el-button>
        <el-button size="small" @click="resetFilters">重置</el-button>
      </div>
    </div>

    <div class="metric-grid pilot-release-metrics">
      <div class="metric"><span>试点租户</span><strong>{{ filteredRows.length }}</strong></div>
      <div class="metric"><span>可进入</span><strong>{{ readinessCount('ready') }}</strong></div>
      <div class="metric"><span>阻塞</span><strong>{{ readinessCount('blocked') }}</strong></div>
      <div class="metric"><span>有警告</span><strong>{{ readinessCount('warning') }}</strong></div>
      <div class="metric"><span>待检查</span><strong>{{ readinessCount('unchecked') }}</strong></div>
    </div>

    <div class="section-panel pilot-release-table-panel">
      <div class="section-head">
        <div>
          <h2>试点租户队列</h2>
          <p>内部试点准入仅用于运营判断，不触发生产部署、计费或外部通知。</p>
        </div>
      </div>
      <el-table :data="filteredRows" size="small" border empty-text="暂无试点发布租户">
        <el-table-column prop="tenantId" label="租户ID" width="90" />
        <el-table-column prop="tenantName" label="企业" min-width="160">
          <template slot-scope="{ row }">{{ row.tenantName || row.name || '-' }}</template>
        </el-table-column>
        <el-table-column label="试点状态" min-width="110">
          <template slot-scope="{ row }">
            <el-tag size="mini" :type="pilotStatusTagType(row.pilotStatus)">
              {{ pilotStatusLabel(row.pilotStatus) }}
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
        <el-table-column label="阻塞项" min-width="220">
          <template slot-scope="{ row }">
            <div class="blocking-cell">
              <span v-if="!blockingItems(row).length">暂无阻塞</span>
              <el-tag
                v-for="item in blockingItems(row).slice(0, 3)"
                :key="item.item || item.gateItem || item"
                size="mini"
                type="danger"
              >
                {{ gateItemLabel(item.item || item.gateItem || item) }}
              </el-tag>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="最近升级" min-width="180">
          <template slot-scope="{ row }">{{ latestUpgradeText(row) }}</template>
        </el-table-column>
        <el-table-column prop="operatorUserId" label="运营负责人" width="110">
          <template slot-scope="{ row }">{{ row.operatorUserId || row.changedByUserId || '-' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="220">
          <template slot-scope="{ row }">
            <el-button type="text" @click="openReadiness(row)">准入摘要</el-button>
            <el-button type="text" @click="openGateChecklist(row)">门禁清单</el-button>
            <el-button type="text" @click="openVersionHistory(row)">版本记录</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog title="发布前准入摘要" :visible.sync="readinessDialogVisible" width="820px">
      <div v-loading="readinessLoading">
        <el-alert
          title="仅展示内部试点准入聚合，不展示租户客户、合同、附件或运营备注明细。"
          type="info"
          show-icon
          :closable="false"
          class="dialog-alert"
        />
        <el-descriptions v-if="readinessDetail" :column="3" border size="small">
          <el-descriptions-item label="租户ID">{{ readinessDetail.tenantId }}</el-descriptions-item>
          <el-descriptions-item label="门禁结论">
            {{ readinessStatusLabel(readinessDetail.readinessStatus) }}
          </el-descriptions-item>
          <el-descriptions-item label="配置完成度">
            {{ readinessDetail.configurationCompletionPercent || 0 }}%
          </el-descriptions-item>
          <el-descriptions-item label="系统健康">
            {{ readinessDetail.systemHealthLevel || '待核对' }}
          </el-descriptions-item>
          <el-descriptions-item label="容量等级">
            {{ capacityLevelLabel(readinessDetail.capacityLevel) }}
          </el-descriptions-item>
          <el-descriptions-item label="关键权限">
            {{ keyPermissionStatusLabel(readinessDetail.keyPermissionStatus) }}
          </el-descriptions-item>
        </el-descriptions>

        <h3 class="detail-title">阻塞项</h3>
        <el-table :data="readinessBlockingItems" size="small" border empty-text="暂无阻塞项">
          <el-table-column prop="item" label="项目" min-width="150">
            <template slot-scope="{ row }">{{ gateItemLabel(row.item) }}</template>
          </el-table-column>
          <el-table-column prop="reason" label="原因" min-width="240" />
          <el-table-column prop="suggestedAction" label="建议动作" min-width="260" />
        </el-table>

        <h3 class="detail-title">处理建议</h3>
        <ul class="suggestion-list">
          <li v-for="item in readinessSuggestedActions" :key="item">{{ item }}</li>
          <li v-if="!readinessSuggestedActions.length">暂无待处理建议</li>
        </ul>
      </div>
      <span slot="footer">
        <el-button @click="readinessDialogVisible = false">关闭</el-button>
      </span>
    </el-dialog>

    <el-dialog title="试点发布门禁清单" :visible.sync="gateDialogVisible" width="900px">
      <el-table
        v-loading="gateLoading"
        :data="gateChecklistRows"
        size="small"
        border
        empty-text="暂无门禁清单"
      >
        <el-table-column prop="gateItem" label="门禁项" min-width="170">
          <template slot-scope="{ row }">{{ gateItemLabel(row.gateItem) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template slot-scope="{ row }">
            <el-tag size="mini" :type="gateStatusTagType(row.status)">
              {{ gateStatusLabel(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="checkedByUserId" label="检查人" width="100" />
        <el-table-column prop="checkedAt" label="检查时间" min-width="150" />
        <el-table-column prop="blockReason" label="阻塞原因" min-width="220">
          <template slot-scope="{ row }">{{ row.blockReason || row.passRemark || row.waiverReason || '-' }}</template>
        </el-table-column>
      </el-table>
      <span slot="footer">
        <el-button @click="gateDialogVisible = false">关闭</el-button>
      </span>
    </el-dialog>

    <el-dialog title="试点版本记录" :visible.sync="versionDialogVisible" width="820px">
      <div v-loading="versionLoading">
        <el-descriptions v-if="versionDetail" :column="3" border size="small" class="version-summary">
          <el-descriptions-item label="租户ID">{{ versionDetail.tenantId }}</el-descriptions-item>
          <el-descriptions-item label="当前版本">
            {{ versionDetail.currentVersionNo || '未发布' }}
          </el-descriptions-item>
          <el-descriptions-item label="最近升级">
            {{ versionDetail.lastUpgradedAt || '-' }}
          </el-descriptions-item>
        </el-descriptions>
        <el-table :data="versionHistoryRows" size="small" border empty-text="暂无升级记录">
          <el-table-column prop="previousVersionNo" label="升级前" width="110">
            <template slot-scope="{ row }">{{ row.previousVersionNo || '-' }}</template>
          </el-table-column>
          <el-table-column prop="versionNo" label="升级后" width="110" />
          <el-table-column prop="changeSummary" label="变更摘要" min-width="260" />
          <el-table-column prop="upgradedByUserId" label="升级人" width="100" />
          <el-table-column prop="upgradedAt" label="升级时间" min-width="150" />
        </el-table>
      </div>
      <span slot="footer">
        <el-button @click="versionDialogVisible = false">关闭</el-button>
      </span>
    </el-dialog>
  </section>
</template>

<script>
import {
  fetchPlatformPilotReleaseWorkbench,
  fetchPlatformPilotTenantGates,
  fetchPlatformPilotTenantReadiness,
  fetchPlatformPilotTenantVersionSummary
} from '../api/platform'

// 构造试点发布工作台默认筛选条件，避免重置时遗漏筛选字段。
function createDefaultFilters() {
  return {
    gateStatusFilter: '',
    versionNoFilter: '',
    operatorUserId: undefined,
    pilotStatusFilter: ''
  }
}

// 将后端可能返回的空值统一转为空数组，保证表格渲染稳定。
function normalizeRows(rows) {
  return Array.isArray(rows) ? rows : []
}

export default {
  name: 'PlatformPilotReleaseWorkbench',
  // 初始化工作台筛选、列表和三个详情弹窗状态。
  data() {
    return {
      loading: false,
      rows: [],
      filters: createDefaultFilters(),
      readinessDialogVisible: false,
      readinessLoading: false,
      readinessDetail: null,
      gateDialogVisible: false,
      gateLoading: false,
      gateChecklistRows: [],
      versionDialogVisible: false,
      versionLoading: false,
      versionDetail: null,
      versionHistoryRows: []
    }
  },
  computed: {
    // 前端保留一次筛选兜底，后端暂不可用筛选参数时页面仍能按聚合字段收敛结果。
    filteredRows() {
      return this.rows.filter(row => {
        if (this.filters.gateStatusFilter && row.readinessStatus !== this.filters.gateStatusFilter) {
          return false
        }
        if (this.filters.versionNoFilter && row.currentVersionNo !== this.filters.versionNoFilter) {
          return false
        }
        if (this.filters.operatorUserId && Number(row.operatorUserId || row.changedByUserId || 0) !== Number(this.filters.operatorUserId)) {
          return false
        }
        if (this.filters.pilotStatusFilter && row.pilotStatus !== this.filters.pilotStatusFilter) {
          return false
        }
        return true
      })
    },
    // 准入摘要阻塞项统一做数组兜底，避免接口返回空值影响弹窗表格。
    readinessBlockingItems() {
      return this.readinessDetail && Array.isArray(this.readinessDetail.blockingItems)
        ? this.readinessDetail.blockingItems
        : []
    },
    // 准入摘要建议动作统一做数组兜底。
    readinessSuggestedActions() {
      return this.readinessDetail && Array.isArray(this.readinessDetail.suggestedActions)
        ? this.readinessDetail.suggestedActions
        : []
    }
  },
  created() {
    this.loadWorkbench()
  },
  methods: {
    // 加载试点发布工作台列表，接口只返回门禁、版本和试点状态聚合字段。
    async loadWorkbench() {
      this.loading = true
      try {
        const response = await fetchPlatformPilotReleaseWorkbench(this.buildWorkbenchParams())
        this.rows = normalizeRows(response.data.data)
      } finally {
        this.loading = false
      }
    },
    // 构造后端筛选参数，空值统一不传。
    buildWorkbenchParams() {
      return {
        gateStatus: this.filters.gateStatusFilter || undefined,
        versionNo: this.filters.versionNoFilter || undefined,
        operatorUserId: this.filters.operatorUserId || undefined,
        pilotStatus: this.filters.pilotStatusFilter || undefined
      }
    },
    // 重置筛选并重新加载工作台列表。
    async resetFilters() {
      this.filters = createDefaultFilters()
      await this.loadWorkbench()
    },
    // 打开准入摘要弹窗，详情只展示内部试点准入聚合。
    async openReadiness(row) {
      this.readinessDialogVisible = true
      this.readinessLoading = true
      this.readinessDetail = null
      try {
        const response = await fetchPlatformPilotTenantReadiness(row.tenantId)
        this.readinessDetail = response.data.data || {}
      } finally {
        this.readinessLoading = false
      }
    },
    // 打开门禁清单弹窗，展示门禁状态、检查时间和受控原因摘要。
    async openGateChecklist(row) {
      this.gateDialogVisible = true
      this.gateLoading = true
      this.gateChecklistRows = []
      try {
        const response = await fetchPlatformPilotTenantGates(row.tenantId)
        this.gateChecklistRows = normalizeRows(response.data.data)
      } finally {
        this.gateLoading = false
      }
    },
    // 打开版本记录弹窗，展示当前版本和最近升级记录。
    async openVersionHistory(row) {
      this.versionDialogVisible = true
      this.versionLoading = true
      this.versionDetail = null
      this.versionHistoryRows = []
      try {
        const response = await fetchPlatformPilotTenantVersionSummary(row.tenantId)
        this.versionDetail = response.data.data || {}
        this.versionHistoryRows = normalizeRows(this.versionDetail.recentUpgrades)
      } finally {
        this.versionLoading = false
      }
    },
    readinessCount(status) {
      return this.filteredRows.filter(row => row.readinessStatus === status).length
    },
    blockingItems(row) {
      return Array.isArray(row.blockingItems) ? row.blockingItems : []
    },
    latestUpgradeText(row) {
      const upgrades = Array.isArray(row.recentUpgrades) ? row.recentUpgrades : []
      const latest = upgrades[0]
      if (!latest) {
        return row.lastUpgradedAt || '-'
      }
      return `${latest.previousVersionNo || '-'} → ${latest.versionNo || '-'}`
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
    pilotStatusLabel(status) {
      return {
        pending_gate: '待准入',
        trial: '试点中',
        blocked: '阻塞中',
        pending_review: '待复验',
        accepted: '已通过'
      }[status] || '待核对'
    },
    pilotStatusTagType(status) {
      if (status === 'accepted') {
        return 'success'
      }
      if (status === 'blocked') {
        return 'danger'
      }
      if (status === 'trial' || status === 'pending_review') {
        return 'warning'
      }
      return 'info'
    },
    gateStatusLabel(status) {
      return {
        unchecked: '未检查',
        passed: '通过',
        warning: '警告',
        blocked: '阻塞',
        waived: '豁免'
      }[status] || '待核对'
    },
    gateStatusTagType(status) {
      if (status === 'passed' || status === 'waived') {
        return 'success'
      }
      if (status === 'blocked' || status === 'unchecked') {
        return 'danger'
      }
      return 'warning'
    },
    gateItemLabel(item) {
      return {
        tenant_initialization: '租户初始化',
        configuration_completion: '配置完成度',
        data_import: '数据导入',
        permission_assignment: '权限分配',
        system_health: '系统健康',
        security_ops: '安全运维',
        backup_drill_record: '备份演练',
        core_flow_validation: '核心流程'
      }[item] || item || '-'
    },
    capacityLevelLabel(level) {
      return {
        normal: '正常',
        attention: '关注',
        abnormal: '异常'
      }[level] || '待核对'
    },
    keyPermissionStatusLabel(status) {
      return {
        complete: '完整',
        incomplete: '待补齐'
      }[status] || '待核对'
    }
  }
}
</script>

<style scoped>
.pilot-release-page {
  color: #111827;
}

.pilot-release-head {
  align-items: flex-start;
}

.pilot-release-filters {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  justify-content: flex-end;
  max-width: 820px;
}

.gate-status-filter,
.version-filter,
.operator-filter,
.pilot-status-filter {
  width: 150px;
}

.pilot-release-metrics {
  margin-bottom: 18px;
}

.pilot-release-table-panel {
  overflow: hidden;
}

.section-head p {
  margin: 6px 0 0;
  color: #64748b;
  font-size: 13px;
}

.blocking-cell {
  display: flex;
  min-height: 24px;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
}

.dialog-alert,
.version-summary {
  margin-bottom: 14px;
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

@media (max-width: 900px) {
  .pilot-release-filters {
    justify-content: flex-start;
  }

  .gate-status-filter,
  .version-filter,
  .operator-filter,
  .pilot-status-filter {
    width: 100%;
  }
}
</style>
