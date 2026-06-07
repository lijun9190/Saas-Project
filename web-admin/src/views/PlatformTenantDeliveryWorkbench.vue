<template>
  <section v-loading="loading">
    <div class="page-head">
      <div>
        <p class="eyebrow">平台管理后台</p>
        <h1>租户交付工作台</h1>
      </div>
      <div class="delivery-filters">
        <el-select
          v-model="filters.deliveryStatusFilter"
          clearable
          size="small"
          placeholder="交付状态"
          class="delivery-status-filter"
        >
          <el-option
            v-for="item in deliveryStatusOptions"
            :key="item.value"
            :label="item.label"
            :value="item.value"
          />
        </el-select>
        <el-select
          v-model="filters.riskStatusFilter"
          clearable
          size="small"
          placeholder="风险状态"
          class="risk-status-filter"
        >
          <el-option label="高风险" value="high" />
          <el-option label="需关注" value="medium" />
          <el-option label="正常" value="low" />
        </el-select>
        <el-select
          v-model="filters.healthLevelFilter"
          clearable
          size="small"
          placeholder="健康度"
          class="health-status-filter"
        >
          <el-option label="高风险使用" value="high_risk" />
          <el-option label="需关注" value="attention" />
          <el-option label="健康" value="healthy" />
        </el-select>
        <el-date-picker
          v-model="filters.createdTimeRange"
          type="datetimerange"
          size="small"
          value-format="yyyy-MM-dd HH:mm:ss"
          start-placeholder="创建开始"
          end-placeholder="创建结束"
          range-separator="至"
          class="created-time-filter"
        />
        <el-input-number
          v-model="filters.operatorUserId"
          size="small"
          :min="1"
          controls-position="right"
          placeholder="运营负责人ID"
          class="operator-filter"
        />
        <el-button type="primary" size="small" icon="el-icon-search" @click="loadWorkbench">查询</el-button>
        <el-button size="small" @click="toggleHealthSort">健康度排序</el-button>
        <el-button size="small" @click="resetFilters">重置</el-button>
      </div>
    </div>

    <div class="metric-grid delivery-metrics">
      <div class="metric"><span>交付租户</span><strong>{{ filteredRows.length }}</strong></div>
      <div class="metric"><span>高风险</span><strong>{{ riskCount('high') }}</strong></div>
      <div class="metric"><span>高风险使用</span><strong>{{ healthLevelCount('high_risk') }}</strong></div>
      <div class="metric"><span>待培训</span><strong>{{ statusCount('pending_training') }}</strong></div>
      <div class="metric"><span>配置均值</span><strong>{{ averageConfigurationPercent }}%</strong></div>
    </div>

    <div class="section-panel delivery-table-panel">
      <div class="section-head">
        <h2>交付队列</h2>
      </div>
      <el-table :data="displayRows" size="small" border empty-text="暂无交付租户">
        <el-table-column prop="tenantId" label="租户ID" width="90" />
        <el-table-column prop="tenantName" label="企业" min-width="160">
          <template slot-scope="{ row }">{{ row.tenantName || row.name || '-' }}</template>
        </el-table-column>
        <el-table-column label="交付状态" min-width="130">
          <template slot-scope="{ row }">
            <el-tag size="mini" :type="deliveryStatusTagType(row.deliveryStatus)">
              {{ deliveryStatusLabel(row.deliveryStatus) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="初始化" min-width="120">
          <template slot-scope="{ row }">
            <el-tag size="mini" :type="initializationTagType(row.initializationStatus)">
              {{ initializationStatusLabel(row.initializationStatus) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="配置完成度" min-width="160">
          <template slot-scope="{ row }">
            <div class="completion-cell">
              <el-progress
                :percentage="normalizedPercent(row.configurationCompletionPercent)"
                :stroke-width="8"
                :show-text="false"
              />
              <span>{{ normalizedPercent(row.configurationCompletionPercent) }}%</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="管理员" min-width="130">
          <template slot-scope="{ row }">
            <el-tag size="mini" :type="administratorTagType(row.administratorStatus)">
              {{ administratorStatusLabel(row.administratorStatus) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="风险" min-width="110">
          <template slot-scope="{ row }">
            <el-tag size="mini" :type="riskTagType(row.riskStatus)">
              {{ riskStatusLabel(row.riskStatus) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="健康度" min-width="130">
          <template slot-scope="{ row }">
            <el-tag size="mini" :type="healthLevelTagType(row.healthLevel)">
              {{ healthLevelLabel(row.healthLevel) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="关键指标" min-width="220">
          <template slot-scope="{ row }">
            <div class="key-metrics-cell">
              <span>登录 {{ metricValue(row.recentLoginCount) }}</span>
              <span>成员 {{ metricValue(row.activeMemberCount) }}</span>
              <span>客户 {{ metricValue(row.customerCount) }}</span>
              <span>自动化 {{ metricValue(row.automationTriggerCount) }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="recentOperation" label="最近运营处理" min-width="190">
          <template slot-scope="{ row }">{{ row.recentOperation || '-' }}</template>
        </el-table-column>
        <el-table-column prop="createdAt" label="创建时间" min-width="150" />
        <el-table-column label="操作" width="340">
          <template slot-scope="{ row }">
            <el-button type="text" @click="openReadiness(row)">查看摘要</el-button>
            <el-button type="text" @click="openOpsChecklist(row)">检查清单</el-button>
            <el-button type="text" @click="openDeliveryStatusDialog(row)">调整状态</el-button>
            <el-button type="text" @click="openDeliveryStatusHistory(row)">流转历史</el-button>
            <el-button type="text" @click="openOpsDetail(row)">运营详情</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog title="交付准备度摘要" :visible.sync="readinessDialogVisible" width="760px">
      <div v-loading="readinessLoading">
        <el-descriptions v-if="readinessDetail" :column="2" border size="small">
          <el-descriptions-item label="租户ID">{{ readinessDetail.tenantId }}</el-descriptions-item>
          <el-descriptions-item label="初始化状态">
            {{ initializationStatusLabel(readinessDetail.initializationStatus) }}
          </el-descriptions-item>
          <el-descriptions-item label="默认配置应用">
            {{ readinessDetail.defaultConfigApplied ? '已完成' : '待处理' }}
          </el-descriptions-item>
          <el-descriptions-item label="配置完成度">
            {{ readinessDetail.configurationCompletionPercent || 0 }}%
          </el-descriptions-item>
          <el-descriptions-item label="管理员状态">
            {{ administratorStatusLabel(readinessDetail.administratorStatus) }}
          </el-descriptions-item>
          <el-descriptions-item label="管理员数量">{{ readinessDetail.activeAdminCount || 0 }}</el-descriptions-item>
        </el-descriptions>

        <h3 class="detail-title">配置类别</h3>
        <el-table :data="readinessDetail ? readinessDetail.configurationCategories : []" size="small" border empty-text="暂无配置摘要">
          <el-table-column prop="category" label="类别" min-width="150">
            <template slot-scope="{ row }">{{ configCategoryLabel(row.category) }}</template>
          </el-table-column>
          <el-table-column prop="presentCount" label="已有数量" width="100" />
          <el-table-column prop="expectedCount" label="期望数量" width="100" />
          <el-table-column label="状态" width="100">
            <template slot-scope="{ row }">
              <el-tag size="mini" :type="row.complete ? 'success' : 'warning'">
                {{ row.complete ? '完整' : '缺失' }}
              </el-tag>
            </template>
          </el-table-column>
        </el-table>

        <h3 class="detail-title">关键模块</h3>
        <div class="module-strip">
          <span
            v-for="item in moduleItems"
            :key="item.key"
            :class="['module-item', moduleEnabled(item.key) ? 'enabled' : 'pending']"
          >
            {{ item.label }}
          </span>
        </div>

        <h3 class="detail-title">处理建议</h3>
        <ul class="suggestion-list">
          <li v-for="item in readinessSuggestions" :key="item">{{ item }}</li>
          <li v-if="!readinessSuggestions.length">暂无待处理建议</li>
        </ul>
      </div>
      <span slot="footer">
        <el-button @click="readinessDialogVisible = false">关闭</el-button>
      </span>
    </el-dialog>

    <el-dialog title="调整交付状态" :visible.sync="deliveryStatusDialogVisible" width="520px">
      <el-form
        ref="deliveryStatusForm"
        :model="deliveryStatusForm"
        :rules="deliveryStatusRules"
        label-width="110px"
        size="small"
      >
        <el-form-item label="目标状态" prop="targetDeliveryStatus">
          <el-select v-model="deliveryStatusForm.targetDeliveryStatus" placeholder="请选择目标状态">
            <el-option
              v-for="item in deliveryStatusOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="变更原因" prop="statusReason">
          <el-input
            v-model="deliveryStatusForm.statusReason"
            type="textarea"
            :rows="4"
            maxlength="200"
            show-word-limit
            placeholder="请填写状态变更原因"
          />
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button @click="deliveryStatusDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="deliveryStatusSaving" @click="saveDeliveryStatus">保存</el-button>
      </span>
    </el-dialog>

    <el-dialog title="交付状态流转历史" :visible.sync="historyDialogVisible" width="760px">
      <el-table
        v-loading="historyLoading"
        :data="deliveryStatusHistory"
        size="small"
        border
        empty-text="暂无交付状态流转记录"
      >
        <el-table-column prop="fromStatus" label="原状态" min-width="130">
          <template slot-scope="{ row }">{{ deliveryStatusLabel(row.fromStatus) }}</template>
        </el-table-column>
        <el-table-column prop="toStatus" label="目标状态" min-width="130">
          <template slot-scope="{ row }">{{ deliveryStatusLabel(row.toStatus) }}</template>
        </el-table-column>
        <el-table-column prop="reason" label="原因" min-width="220">
          <template slot-scope="{ row }">{{ row.reason || '-' }}</template>
        </el-table-column>
        <el-table-column prop="changedByUserId" label="操作者ID" width="110" />
        <el-table-column prop="changedAt" label="变更时间" min-width="150" />
      </el-table>
      <span slot="footer">
        <el-button @click="historyDialogVisible = false">关闭</el-button>
      </span>
    </el-dialog>

    <el-dialog title="运维检查清单" :visible.sync="opsChecklistDialogVisible" width="820px">
      <el-table
        v-loading="opsChecklistLoading"
        :data="opsChecklistRows"
        size="small"
        border
        empty-text="暂无运维检查项"
      >
        <el-table-column prop="checkCode" label="检查项" min-width="150">
          <template slot-scope="{ row }">{{ checkCodeLabel(row.checkCode) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template slot-scope="{ row }">
            <el-tag size="mini" :type="checkStatusTagType(row.status)">
              {{ checkStatusLabel(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="impact" label="影响" min-width="220" />
        <el-table-column prop="suggestedAction" label="建议动作" min-width="240" />
        <el-table-column prop="lastCheckedAt" label="检查时间" min-width="150" />
      </el-table>
      <span slot="footer">
        <el-button @click="opsChecklistDialogVisible = false">关闭</el-button>
      </span>
    </el-dialog>

    <el-dialog title="租户运营详情" :visible.sync="opsDetailDialogVisible" width="980px" class="ops-detail-dialog">
      <div v-loading="opsDetailLoading">
        <el-alert
          title="仅为内部运营状态，不代表真实支付或外部合同状态"
          type="warning"
          show-icon
          :closable="false"
          class="ops-internal-alert"
        />
        <el-descriptions v-if="currentOpsTenant" :column="3" border size="small" class="ops-summary">
          <el-descriptions-item label="租户ID">{{ currentOpsTenant.tenantId }}</el-descriptions-item>
          <el-descriptions-item label="企业">{{ currentOpsTenant.tenantName || currentOpsTenant.name || '-' }}</el-descriptions-item>
          <el-descriptions-item label="交付状态">
            {{ deliveryStatusLabel(currentOpsTenant.deliveryStatus) }}
          </el-descriptions-item>
          <el-descriptions-item label="生命周期状态">
            {{ lifecycleStatusLabel(currentLifecycleStatus) }}
          </el-descriptions-item>
          <el-descriptions-item label="健康度">
            {{ healthLevelLabel(currentOpsTenant.healthLevel) }}
          </el-descriptions-item>
          <el-descriptions-item label="配置完成度">
            {{ normalizedPercent(currentOpsTenant.configurationCompletionPercent) }}%
          </el-descriptions-item>
        </el-descriptions>

        <el-tabs v-model="opsDetailTab" class="ops-detail-tabs">
          <el-tab-pane label="生命周期" name="lifecycle">
            <el-form
              ref="lifecycleStatusForm"
              :model="lifecycleStatusForm"
              :rules="lifecycleStatusRules"
              inline
              size="small"
              class="inline-editor"
            >
              <el-form-item label="目标状态" prop="lifecycleStatus">
                <el-select v-model="lifecycleStatusForm.lifecycleStatus" placeholder="生命周期状态">
                  <el-option
                    v-for="item in lifecycleStatusOptions"
                    :key="item.value"
                    :label="item.label"
                    :value="item.value"
                  />
                </el-select>
              </el-form-item>
              <el-form-item label="原因" prop="reason">
                <el-input
                  v-model="lifecycleStatusForm.reason"
                  placeholder="生命周期状态变更原因"
                  maxlength="160"
                  class="reason-input"
                />
              </el-form-item>
              <el-form-item>
                <el-button type="primary" :loading="lifecycleStatusSaving" @click="saveLifecycleStatus">保存生命周期</el-button>
              </el-form-item>
            </el-form>

            <el-table :data="lifecycleHistoryRows" size="small" border empty-text="暂无生命周期流转记录">
              <el-table-column prop="fromStatus" label="原状态" min-width="120">
                <template slot-scope="{ row }">{{ lifecycleStatusLabel(row.fromStatus) }}</template>
              </el-table-column>
              <el-table-column prop="toStatus" label="目标状态" min-width="120">
                <template slot-scope="{ row }">{{ lifecycleStatusLabel(row.toStatus) }}</template>
              </el-table-column>
              <el-table-column prop="reason" label="原因" min-width="220" />
              <el-table-column prop="changedByUserId" label="操作者ID" width="110" />
              <el-table-column prop="changedAt" label="变更时间" min-width="150" />
            </el-table>
          </el-tab-pane>

          <el-tab-pane label="运营备注" name="notes">
            <el-form
              ref="opsNoteForm"
              :model="opsNoteForm"
              :rules="opsNoteRules"
              label-width="86px"
              size="small"
              class="ops-note-form"
            >
              <el-row :gutter="12">
                <el-col :span="8">
                  <el-form-item label="备注类型" prop="noteType">
                    <el-select v-model="opsNoteForm.noteType" placeholder="备注类型">
                      <el-option
                        v-for="item in noteTypeOptions"
                        :key="item.value"
                        :label="item.label"
                        :value="item.value"
                      />
                    </el-select>
                  </el-form-item>
                </el-col>
                <el-col :span="8">
                  <el-form-item label="跟进时间">
                    <el-date-picker
                      v-model="opsNoteForm.nextFollowAt"
                      type="datetime"
                      value-format="yyyy-MM-ddTHH:mm:ss"
                      placeholder="下一步跟进时间"
                    />
                  </el-form-item>
                </el-col>
                <el-col :span="8">
                  <el-form-item label="敏感限制">
                    <span class="sensitive-hint">不得包含密码、Token、密钥或外部凭据</span>
                  </el-form-item>
                </el-col>
              </el-row>
              <el-form-item label="备注内容" prop="content">
                <el-input
                  v-model="opsNoteForm.content"
                  type="textarea"
                  :rows="2"
                  maxlength="500"
                  show-word-limit
                  placeholder="新增备注"
                />
              </el-form-item>
              <el-row :gutter="12">
                <el-col :span="12">
                  <el-form-item label="交付问题">
                    <el-input v-model="opsNoteForm.issue" maxlength="180" placeholder="交付问题" />
                  </el-form-item>
                </el-col>
                <el-col :span="12">
                  <el-form-item label="处理结果">
                    <el-input v-model="opsNoteForm.result" maxlength="180" placeholder="处理结果" />
                  </el-form-item>
                </el-col>
              </el-row>
              <el-form-item>
                <el-button type="primary" :loading="opsNoteSaving" @click="submitOpsNote">新增备注</el-button>
              </el-form-item>
            </el-form>

            <el-table :data="opsNoteRows" size="small" border empty-text="暂无运营备注">
              <el-table-column prop="noteType" label="类型" width="100">
                <template slot-scope="{ row }">{{ noteTypeLabel(row.noteType) }}</template>
              </el-table-column>
              <el-table-column prop="content" label="备注内容" min-width="220" />
              <el-table-column prop="issue" label="交付问题" min-width="160" />
              <el-table-column prop="result" label="处理结果" min-width="160" />
              <el-table-column label="下一步跟进" min-width="250">
                <template slot-scope="{ row }">
                  <div class="follow-editor">
                    <el-date-picker
                      v-model="row.nextFollowDraft"
                      type="datetime"
                      size="mini"
                      value-format="yyyy-MM-ddTHH:mm:ss"
                      placeholder="跟进时间"
                    />
                    <el-button type="text" @click="updateOpsNoteFollowTime(row)">更新跟进时间</el-button>
                  </div>
                </template>
              </el-table-column>
              <el-table-column prop="createdByUserId" label="创建人" width="90" />
              <el-table-column label="操作" width="90">
                <template slot-scope="{ row }">
                  <el-button type="text" class="danger-text" @click="deleteOpsNote(row)">软删除</el-button>
                </template>
              </el-table-column>
            </el-table>
          </el-tab-pane>

          <el-tab-pane label="跟进待办" name="todos">
            <div class="todo-toolbar">
              <el-select v-model="todoStatusFilter" size="small" class="todo-status-filter" @change="loadOpsTodos">
                <el-option
                  v-for="item in todoStatusOptions"
                  :key="item.value"
                  :label="item.label"
                  :value="item.value"
                />
              </el-select>
              <el-button size="small" @click="loadOpsTodos">刷新</el-button>
            </div>
            <el-table :data="opsTodoRows" size="small" border empty-text="暂无平台运营待办">
              <el-table-column prop="title" label="标题" min-width="150" />
              <el-table-column prop="content" label="内容" min-width="220" />
              <el-table-column prop="dueAt" label="跟进时间" min-width="150" />
              <el-table-column label="状态" width="100">
                <template slot-scope="{ row }">
                  <el-tag size="mini" :type="todoStatusTagType(row.status)">
                    {{ todoStatusLabel(row.status) }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column prop="ownerUserId" label="负责人" width="90" />
              <el-table-column label="操作" width="110">
                <template slot-scope="{ row }">
                  <el-button
                    v-if="row.storedStatus === 'pending'"
                    type="text"
                    @click="completeOpsTodo(row)"
                  >
                    标记完成
                  </el-button>
                </template>
              </el-table-column>
            </el-table>
          </el-tab-pane>
        </el-tabs>
      </div>
      <span slot="footer">
        <el-button @click="opsDetailDialogVisible = false">关闭</el-button>
      </span>
    </el-dialog>
  </section>
</template>

<script>
import {
  completePlatformTenantOpsTodo,
  createPlatformTenantOpsNote,
  deletePlatformTenantOpsNote,
  fetchPlatformTenantLifecycleHistory,
  fetchPlatformTenantDeliveryReadiness,
  fetchPlatformTenantDeliveryStatusHistory,
  fetchPlatformTenantDeliveryWorkbench,
  fetchPlatformTenantOpsChecklist,
  fetchPlatformTenantOpsNotes,
  fetchPlatformTenantOpsTodos,
  fetchPlatformTenantUsageHealthRows,
  updatePlatformTenantDeliveryStatus,
  updatePlatformTenantLifecycleStatus,
  updatePlatformTenantOpsNoteFollowTime
} from '../api/platform'

// 创建默认筛选条件，重置时避免保留上一轮工作台状态。
function createDefaultFilters() {
  return {
    deliveryStatusFilter: '',
    riskStatusFilter: '',
    healthLevelFilter: '',
    createdTimeRange: [],
    operatorUserId: undefined
  }
}

// 兼容后端返回数组、records 或 list 的工作台列表结构。
function normalizeWorkbenchRows(payload) {
  if (Array.isArray(payload)) {
    return payload
  }
  if (payload && Array.isArray(payload.records)) {
    return payload.records
  }
  if (payload && Array.isArray(payload.list)) {
    return payload.list
  }
  return []
}

// 将健康度聚合指标按租户编号合并到交付工作台行。
function mergeUsageHealthRows(rows, healthRows) {
  const healthByTenant = {}
  healthRows.forEach(item => {
    healthByTenant[item.tenantId] = item
  })
  return rows.map(row => Object.assign({}, row, healthByTenant[row.tenantId] || {}))
}

export default {
  name: 'PlatformTenantDeliveryWorkbench',
  data() {
    return {
      loading: false,
      readinessLoading: false,
      readinessDialogVisible: false,
      deliveryStatusDialogVisible: false,
      deliveryStatusSaving: false,
      historyDialogVisible: false,
      historyLoading: false,
      opsChecklistDialogVisible: false,
      opsChecklistLoading: false,
      opsDetailDialogVisible: false,
      opsDetailLoading: false,
      opsDetailTab: 'lifecycle',
      lifecycleStatusSaving: false,
      opsNoteSaving: false,
      readinessDetail: null,
      currentDeliveryTenant: null,
      currentOpsTenant: null,
      deliveryStatusHistory: [],
      opsChecklistRows: [],
      lifecycleHistoryRows: [],
      opsNoteRows: [],
      opsTodoRows: [],
      usageHealthRows: [],
      healthSortDescending: false,
      todoStatusFilter: 'pending',
      deliveryStatusForm: {
        targetDeliveryStatus: '',
        statusReason: ''
      },
      lifecycleStatusForm: {
        lifecycleStatus: '',
        reason: ''
      },
      opsNoteForm: {
        noteType: 'follow_up',
        content: '',
        issue: '',
        result: '',
        nextFollowAt: ''
      },
      deliveryStatusRules: {
        targetDeliveryStatus: [
          { required: true, message: '请选择目标交付状态', trigger: 'change' }
        ],
        statusReason: [
          { required: true, message: '状态变更原因不能为空', trigger: 'blur' }
        ]
      },
      lifecycleStatusRules: {
        lifecycleStatus: [
          { required: true, message: '请选择生命周期状态', trigger: 'change' }
        ],
        reason: [
          { required: true, message: '生命周期状态变更原因不能为空', trigger: 'blur' }
        ]
      },
      opsNoteRules: {
        content: [
          { required: true, message: '备注内容不能为空', trigger: 'blur' }
        ]
      },
      rows: [],
      filters: createDefaultFilters(),
      deliveryStatusOptions: [
        { value: 'pending_initialization', label: '待初始化' },
        { value: 'initialized', label: '已初始化' },
        { value: 'pending_training', label: '待培训' },
        { value: 'trial', label: '试用中' },
        { value: 'production', label: '正式使用' },
        { value: 'suspended', label: '暂停' },
        { value: 'archived', label: '归档' }
      ],
      lifecycleStatusOptions: [
        { value: 'trial', label: '试用' },
        { value: 'formal', label: '正式' },
        { value: 'suspended', label: '暂停' },
        { value: 'expiry_reminder', label: '到期提醒' },
        { value: 'archived', label: '归档' }
      ],
      noteTypeOptions: [
        { value: 'follow_up', label: '跟进' },
        { value: 'delivery_issue', label: '交付问题' },
        { value: 'result', label: '处理结果' }
      ],
      todoStatusOptions: [
        { value: 'pending', label: '待完成' },
        { value: 'overdue', label: '逾期' },
        { value: 'completed', label: '已完成' },
        { value: 'canceled', label: '已取消' }
      ],
      moduleItems: [
        { key: 'dictionaryConfigured', label: '字典' },
        { key: 'stageConfigured', label: '阶段' },
        { key: 'numberingRuleConfigured', label: '编号' },
        { key: 'businessRuleConfigured', label: '规则' },
        { key: 'reportViewConfigured', label: '报表视图' }
      ]
    }
  },
  computed: {
    // 前端保留一次筛选兜底，后端暂不可用筛选参数时页面仍能按当前聚合字段收敛结果。
    filteredRows() {
      return this.rows.filter(row => {
        if (this.filters.deliveryStatusFilter && row.deliveryStatus !== this.filters.deliveryStatusFilter) {
          return false
        }
        if (this.filters.riskStatusFilter && row.riskStatus !== this.filters.riskStatusFilter) {
          return false
        }
        if (this.filters.healthLevelFilter && row.healthLevel !== this.filters.healthLevelFilter) {
          return false
        }
        if (this.filters.operatorUserId && Number(row.operatorUserId || row.changedByUserId || 0) !== Number(this.filters.operatorUserId)) {
          return false
        }
        return this.inCreatedTimeRange(row.createdAt)
      })
    },
    // 健康度排序只影响当前页面展示，不改变后端交付队列顺序。
    displayRows() {
      const rows = this.filteredRows.slice()
      if (!this.healthSortDescending) {
        return rows
      }
      return rows.sort((left, right) => this.healthLevelRank(right.healthLevel) - this.healthLevelRank(left.healthLevel))
    },
    // 配置平均值用于运营快速识别本页租户初始化质量。
    averageConfigurationPercent() {
      if (!this.filteredRows.length) {
        return 0
      }
      const total = this.filteredRows.reduce((sum, row) => sum + this.normalizedPercent(row.configurationCompletionPercent), 0)
      return Math.round(total / this.filteredRows.length)
    },
    readinessSuggestions() {
      return this.readinessDetail && Array.isArray(this.readinessDetail.suggestions)
        ? this.readinessDetail.suggestions
        : []
    },
    currentLifecycleStatus() {
      const latest = this.lifecycleHistoryRows && this.lifecycleHistoryRows.length
        ? this.lifecycleHistoryRows[0]
        : null
      return latest ? latest.toStatus : this.lifecycleStatusForm.lifecycleStatus
    }
  },
  created() {
    this.loadWorkbench()
  },
  methods: {
    // 加载交付工作台列表，后端只返回平台运营聚合摘要。
    async loadWorkbench() {
      this.loading = true
      try {
        const [workbenchResponse, healthResponse] = await Promise.all([
          fetchPlatformTenantDeliveryWorkbench(this.buildWorkbenchParams()),
          fetchPlatformTenantUsageHealthRows()
        ])
        const healthRows = normalizeWorkbenchRows(healthResponse.data.data)
        this.usageHealthRows = healthRows
        this.rows = mergeUsageHealthRows(normalizeWorkbenchRows(workbenchResponse.data.data), healthRows)
      } finally {
        this.loading = false
      }
    },
    // 构造后端筛选参数，空值统一不传。
    buildWorkbenchParams() {
      const range = Array.isArray(this.filters.createdTimeRange) ? this.filters.createdTimeRange : []
      return {
        deliveryStatus: this.filters.deliveryStatusFilter || undefined,
        riskStatus: this.filters.riskStatusFilter || undefined,
        healthLevel: this.filters.healthLevelFilter || undefined,
        createdStartTime: range[0] || undefined,
        createdEndTime: range[1] || undefined,
        operatorUserId: this.filters.operatorUserId || undefined
      }
    },
    // 重置筛选并重新拉取工作台列表。
    async resetFilters() {
      this.filters = createDefaultFilters()
      this.healthSortDescending = false
      await this.loadWorkbench()
    },
    // 切换健康度排序，便于运营优先查看未使用起来的租户。
    toggleHealthSort() {
      this.healthSortDescending = !this.healthSortDescending
    },
    // 打开单租户准备度摘要，详情仍只展示聚合类别和处理建议。
    async openReadiness(row) {
      this.readinessDialogVisible = true
      this.readinessLoading = true
      this.readinessDetail = null
      try {
        const response = await fetchPlatformTenantDeliveryReadiness(row.tenantId)
        this.readinessDetail = response.data.data || {}
      } finally {
        this.readinessLoading = false
      }
    },
    // 打开交付状态调整弹窗，默认带入当前状态并要求平台运营填写变更原因。
    openDeliveryStatusDialog(row) {
      this.currentDeliveryTenant = row
      this.deliveryStatusForm = {
        targetDeliveryStatus: row.deliveryStatus || 'pending_initialization',
        statusReason: ''
      }
      this.deliveryStatusDialogVisible = true
      this.$nextTick(() => {
        if (this.$refs.deliveryStatusForm) {
          this.$refs.deliveryStatusForm.clearValidate()
        }
      })
    },
    // 保存交付状态变更，服务端继续兜底校验平台权限、状态枚举和审计历史。
    saveDeliveryStatus() {
      if (!this.currentDeliveryTenant || !this.currentDeliveryTenant.tenantId) {
        return
      }
      this.$refs.deliveryStatusForm.validate(async valid => {
        if (!valid) {
          return
        }
        this.deliveryStatusSaving = true
        try {
          await updatePlatformTenantDeliveryStatus(this.currentDeliveryTenant.tenantId, {
            deliveryStatus: this.deliveryStatusForm.targetDeliveryStatus,
            reason: this.deliveryStatusForm.statusReason
          })
          this.deliveryStatusDialogVisible = false
          await this.loadWorkbench()
          if (this.$message) {
            this.$message.success('交付状态已更新')
          }
        } finally {
          this.deliveryStatusSaving = false
        }
      })
    },
    // 查询交付状态流转历史，列表仅展示平台运营审计字段。
    async openDeliveryStatusHistory(row) {
      this.currentDeliveryTenant = row
      this.historyDialogVisible = true
      this.historyLoading = true
      this.deliveryStatusHistory = []
      try {
        const response = await fetchPlatformTenantDeliveryStatusHistory(row.tenantId)
        const payload = response.data.data
        this.deliveryStatusHistory = Array.isArray(payload) ? payload : []
      } finally {
        this.historyLoading = false
      }
    },
    // 打开单租户运维检查清单，后端只返回只读检查项和建议动作。
    async openOpsChecklist(row) {
      this.currentDeliveryTenant = row
      this.opsChecklistDialogVisible = true
      this.opsChecklistLoading = true
      this.opsChecklistRows = []
      try {
        const response = await fetchPlatformTenantOpsChecklist(row.tenantId)
        this.opsChecklistRows = normalizeWorkbenchRows(response.data.data)
      } finally {
        this.opsChecklistLoading = false
      }
    },
    // 打开运营详情弹窗，集中展示生命周期状态、交付状态、运营备注和平台待办。
    async openOpsDetail(row) {
      this.currentOpsTenant = row
      this.opsDetailDialogVisible = true
      this.opsDetailLoading = true
      this.opsDetailTab = 'lifecycle'
      this.todoStatusFilter = 'pending'
      this.lifecycleStatusForm = {
        lifecycleStatus: '',
        reason: ''
      }
      this.resetOpsNoteForm()
      try {
        await Promise.all([
          this.loadLifecycleHistory(),
          this.loadOpsNotes(),
          this.loadOpsTodos()
        ])
      } finally {
        this.opsDetailLoading = false
      }
    },
    // 加载生命周期历史，最新一条目标状态作为当前内部生命周期状态。
    async loadLifecycleHistory() {
      if (!this.currentOpsTenant || !this.currentOpsTenant.tenantId) {
        return
      }
      const response = await fetchPlatformTenantLifecycleHistory(this.currentOpsTenant.tenantId)
      this.lifecycleHistoryRows = normalizeWorkbenchRows(response.data.data)
      const latest = this.lifecycleHistoryRows[0]
      this.lifecycleStatusForm.lifecycleStatus = latest ? latest.toStatus : (this.lifecycleStatusForm.lifecycleStatus || 'trial')
    },
    // 保存生命周期状态变更，状态仅写入平台内部运营历史。
    saveLifecycleStatus() {
      if (!this.currentOpsTenant || !this.currentOpsTenant.tenantId) {
        return
      }
      this.$refs.lifecycleStatusForm.validate(async valid => {
        if (!valid) {
          return
        }
        this.lifecycleStatusSaving = true
        try {
          await updatePlatformTenantLifecycleStatus(this.currentOpsTenant.tenantId, {
            lifecycleStatus: this.lifecycleStatusForm.lifecycleStatus,
            reason: this.lifecycleStatusForm.reason
          })
          this.lifecycleStatusForm.reason = ''
          await this.loadLifecycleHistory()
          if (this.$message) {
            this.$message.success('生命周期状态已更新')
          }
        } finally {
          this.lifecycleStatusSaving = false
        }
      })
    },
    // 加载平台运营备注，备注只属于平台运营域。
    async loadOpsNotes() {
      if (!this.currentOpsTenant || !this.currentOpsTenant.tenantId) {
        return
      }
      const response = await fetchPlatformTenantOpsNotes(this.currentOpsTenant.tenantId)
      this.opsNoteRows = normalizeWorkbenchRows(response.data.data).map(item => Object.assign({}, item, {
        nextFollowDraft: this.formatInputTime(item.nextFollowAt)
      }))
    },
    // 重置运营备注表单，避免上一条备注内容影响下一次新增。
    resetOpsNoteForm() {
      this.opsNoteForm = {
        noteType: 'follow_up',
        content: '',
        issue: '',
        result: '',
        nextFollowAt: ''
      }
    },
    // 新增运营备注，后端继续拒绝密码、Token、密钥或外部凭据。
    submitOpsNote() {
      if (!this.currentOpsTenant || !this.currentOpsTenant.tenantId) {
        return
      }
      this.$refs.opsNoteForm.validate(async valid => {
        if (!valid) {
          return
        }
        this.opsNoteSaving = true
        try {
          await createPlatformTenantOpsNote(this.currentOpsTenant.tenantId, {
            noteType: this.opsNoteForm.noteType,
            content: this.opsNoteForm.content,
            issue: this.opsNoteForm.issue || undefined,
            result: this.opsNoteForm.result || undefined,
            nextFollowAt: this.opsNoteForm.nextFollowAt || undefined
          })
          this.resetOpsNoteForm()
          await Promise.all([this.loadOpsNotes(), this.loadOpsTodos()])
          if (this.$message) {
            this.$message.success('运营备注已新增')
          }
        } finally {
          this.opsNoteSaving = false
        }
      })
    },
    // 更新备注的下一步跟进时间，服务端同步同一备注的既有待办。
    async updateOpsNoteFollowTime(row) {
      if (!this.currentOpsTenant || !this.currentOpsTenant.tenantId || !row.noteId || !row.nextFollowDraft) {
        return
      }
      await updatePlatformTenantOpsNoteFollowTime(this.currentOpsTenant.tenantId, row.noteId, {
        nextFollowAt: row.nextFollowDraft
      })
      await Promise.all([this.loadOpsNotes(), this.loadOpsTodos()])
      if (this.$message) {
        this.$message.success('更新跟进时间成功')
      }
    },
    // 软删除平台运营备注，不影响租户 CRM 客户备注。
    async deleteOpsNote(row) {
      if (!this.currentOpsTenant || !this.currentOpsTenant.tenantId || !row.noteId) {
        return
      }
      await deletePlatformTenantOpsNote(this.currentOpsTenant.tenantId, row.noteId)
      await Promise.all([this.loadOpsNotes(), this.loadOpsTodos()])
      if (this.$message) {
        this.$message.success('运营备注已软删除')
      }
    },
    // 加载平台运营待办，状态筛选支持逾期、已完成和已取消。
    async loadOpsTodos() {
      if (!this.currentOpsTenant || !this.currentOpsTenant.tenantId) {
        return
      }
      const response = await fetchPlatformTenantOpsTodos(this.currentOpsTenant.tenantId, {
        status: this.todoStatusFilter || undefined
      })
      this.opsTodoRows = normalizeWorkbenchRows(response.data.data)
    },
    // 标记平台待办完成，完成动作不通知租户用户。
    async completeOpsTodo(row) {
      if (!this.currentOpsTenant || !this.currentOpsTenant.tenantId || !row.todoId) {
        return
      }
      await completePlatformTenantOpsTodo(this.currentOpsTenant.tenantId, row.todoId)
      await this.loadOpsTodos()
      if (this.$message) {
        this.$message.success('待办已标记完成')
      }
    },
    inCreatedTimeRange(createdAt) {
      const range = this.filters.createdTimeRange || []
      if (!range.length || !createdAt) {
        return true
      }
      const time = String(createdAt)
      return (!range[0] || time >= range[0]) && (!range[1] || time <= range[1])
    },
    riskCount(riskStatus) {
      return this.filteredRows.filter(row => row.riskStatus === riskStatus).length
    },
    healthLevelCount(healthLevel) {
      return this.filteredRows.filter(row => row.healthLevel === healthLevel).length
    },
    statusCount(deliveryStatus) {
      return this.filteredRows.filter(row => row.deliveryStatus === deliveryStatus).length
    },
    metricValue(value) {
      return Number(value || 0)
    },
    healthLevelRank(healthLevel) {
      return {
        healthy: 1,
        attention: 2,
        high_risk: 3
      }[healthLevel] || 0
    },
    healthLevelLabel(healthLevel) {
      return {
        high_risk: '高风险使用',
        attention: '需关注',
        healthy: '健康'
      }[healthLevel] || '待评估'
    },
    healthLevelTagType(healthLevel) {
      if (healthLevel === 'high_risk') {
        return 'danger'
      }
      if (healthLevel === 'attention') {
        return 'warning'
      }
      if (healthLevel === 'healthy') {
        return 'success'
      }
      return 'info'
    },
    normalizedPercent(value) {
      const percent = Number(value || 0)
      if (percent < 0) {
        return 0
      }
      if (percent > 100) {
        return 100
      }
      return Math.round(percent)
    },
    deliveryStatusLabel(status) {
      const item = this.deliveryStatusOptions.find(option => option.value === status)
      return item ? item.label : '未设置'
    },
    deliveryStatusTagType(status) {
      if (status === 'production') {
        return 'success'
      }
      if (status === 'suspended' || status === 'archived') {
        return 'danger'
      }
      if (status === 'trial' || status === 'pending_training') {
        return 'warning'
      }
      return 'info'
    },
    lifecycleStatusLabel(status) {
      const item = this.lifecycleStatusOptions.find(option => option.value === status)
      return item ? item.label : '未设置'
    },
    noteTypeLabel(noteType) {
      const item = this.noteTypeOptions.find(option => option.value === noteType)
      return item ? item.label : noteType || '-'
    },
    todoStatusLabel(status) {
      return {
        pending: '待完成',
        overdue: '逾期',
        completed: '已完成',
        canceled: '已取消'
      }[status] || '待核对'
    },
    todoStatusTagType(status) {
      if (status === 'overdue') {
        return 'danger'
      }
      if (status === 'completed') {
        return 'success'
      }
      if (status === 'canceled') {
        return 'info'
      }
      return 'warning'
    },
    formatInputTime(value) {
      if (!value) {
        return ''
      }
      return String(value).replace(' ', 'T').slice(0, 19)
    },
    initializationStatusLabel(status) {
      return {
        pending: '待初始化',
        success: '初始化成功',
        failed: '初始化失败'
      }[status] || '待核对'
    },
    initializationTagType(status) {
      if (status === 'success') {
        return 'success'
      }
      if (status === 'failed') {
        return 'danger'
      }
      return 'warning'
    },
    administratorStatusLabel(status) {
      return {
        missing: '缺少管理员',
        active_not_logged_in: '未登录',
        active_logged_in: '已登录'
      }[status] || '待核对'
    },
    administratorTagType(status) {
      if (status === 'active_logged_in') {
        return 'success'
      }
      if (status === 'missing') {
        return 'danger'
      }
      return 'warning'
    },
    riskStatusLabel(status) {
      return {
        high: '高风险',
        medium: '需关注',
        low: '正常'
      }[status] || '待核对'
    },
    riskTagType(status) {
      if (status === 'high') {
        return 'danger'
      }
      if (status === 'medium') {
        return 'warning'
      }
      return 'success'
    },
    configCategoryLabel(category) {
      return {
        dictionary: '字典配置',
        stage: '阶段配置',
        numbering_rule: '自动编号',
        business_rule: '业务规则',
        report_view: '默认报表视图'
      }[category] || category || '-'
    },
    moduleEnabled(key) {
      const modules = this.readinessDetail && this.readinessDetail.keyModules
        ? this.readinessDetail.keyModules
        : {}
      return Boolean(modules[key])
    },
    checkCodeLabel(checkCode) {
      return {
        initialization: '初始化',
        default_config: '默认配置',
        administrator_login: '管理员登录',
        key_permission: '关键权限',
        capacity: '容量',
        abnormal_operation: '异常操作'
      }[checkCode] || checkCode || '-'
    },
    checkStatusLabel(status) {
      return {
        pass: '正常',
        warning: '需关注',
        risk: '风险'
      }[status] || '待核对'
    },
    checkStatusTagType(status) {
      if (status === 'risk') {
        return 'danger'
      }
      if (status === 'warning') {
        return 'warning'
      }
      return 'success'
    }
  }
}
</script>

<style scoped>
.delivery-filters {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  justify-content: flex-end;
  max-width: 900px;
}

.delivery-status-filter,
.risk-status-filter,
.health-status-filter {
  width: 132px;
}

.created-time-filter {
  width: 330px;
}

.operator-filter {
  width: 150px;
}

.delivery-metrics {
  margin-bottom: 18px;
}

.delivery-table-panel {
  overflow: hidden;
}

.completion-cell {
  display: grid;
  grid-template-columns: minmax(80px, 1fr) 42px;
  gap: 8px;
  align-items: center;
}

.key-metrics-cell {
  display: grid;
  grid-template-columns: repeat(2, minmax(76px, 1fr));
  gap: 4px 10px;
  color: #374151;
  font-size: 12px;
  line-height: 1.5;
}

.detail-title {
  margin: 18px 0 10px;
  color: #111827;
  font-size: 15px;
  font-weight: 700;
}

.module-strip {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.module-item {
  display: inline-flex;
  min-width: 76px;
  align-items: center;
  justify-content: center;
  padding: 6px 10px;
  border: 1px solid #dbe4ee;
  border-radius: 6px;
  font-size: 12px;
}

.module-item.enabled {
  color: #047857;
  background: #ecfdf5;
  border-color: #a7f3d0;
}

.module-item.pending {
  color: #92400e;
  background: #fffbeb;
  border-color: #fde68a;
}

.suggestion-list {
  margin: 0;
  padding-left: 18px;
  color: #374151;
  line-height: 1.8;
}

.ops-internal-alert {
  margin-bottom: 14px;
}

.ops-summary {
  margin-bottom: 12px;
}

.ops-detail-tabs {
  margin-top: 12px;
}

.inline-editor {
  margin-bottom: 12px;
}

.reason-input {
  width: 260px;
}

.ops-note-form {
  margin-bottom: 14px;
}

.sensitive-hint {
  color: #92400e;
  font-size: 12px;
}

.follow-editor {
  display: grid;
  grid-template-columns: minmax(160px, 1fr) 86px;
  gap: 8px;
  align-items: center;
}

.todo-toolbar {
  display: flex;
  gap: 8px;
  margin-bottom: 12px;
}

.todo-status-filter {
  width: 140px;
}

.danger-text {
  color: #dc2626;
}

@media (max-width: 900px) {
  .delivery-filters {
    justify-content: flex-start;
  }

  .created-time-filter {
    width: 100%;
  }
}
</style>
