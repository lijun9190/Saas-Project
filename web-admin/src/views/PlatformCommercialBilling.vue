<template>
  <section class="platform-commercial-billing">
    <div class="page-head">
      <div>
        <p class="eyebrow">平台管理后台</p>
        <h1>商业运营</h1>
      </div>
      <div class="page-actions">
        <el-button icon="el-icon-refresh" :loading="loading" @click="loadWorkbench">刷新</el-button>
        <el-button type="primary" icon="el-icon-edit" :disabled="!selectedTenant || !canManageCommercialBilling" @click="openFollowupDialog">
          记录跟进
        </el-button>
        <el-button type="primary" icon="el-icon-plus" :disabled="!selectedTenant || !canManageCommercialBilling" @click="openBillDialog">
          创建内部账单
        </el-button>
      </div>
    </div>

    <el-alert
      class="boundary-alert"
      title="内部账单不是发票，不接真实支付；页面仅维护平台内部应收、用量和商务跟进口径。"
      type="warning"
      :closable="false"
      show-icon
    />

    <div class="billing-layout">
      <el-card shadow="never" class="tenant-panel">
        <div class="toolbar">
          <el-input
            v-model.trim="filters.keyword"
            size="small"
            clearable
            prefix-icon="el-icon-search"
            placeholder="租户ID或套餐编码"
            @clear="applyFilters"
            @keyup.enter.native="applyFilters"
          />
          <el-select v-model="filters.status" clearable size="small" placeholder="订阅状态" @change="applyFilters">
            <el-option label="试用中" value="trialing" />
            <el-option label="待转正式" value="pending_formal" />
            <el-option label="正式" value="formal" />
            <el-option label="暂停" value="suspended" />
            <el-option label="已到期" value="expired" />
          </el-select>
        </div>

        <el-table
          v-loading="loading"
          :data="filteredSubscriptions"
          row-key="tenantId"
          stripe
          empty-text="暂无租户订阅"
          @row-click="openTenant"
        >
          <el-table-column prop="tenantId" label="租户" width="88" />
          <el-table-column label="租户订阅" min-width="160">
            <template slot-scope="{ row }">
              <strong>{{ row.planName || row.planCode || '-' }}</strong>
              <span class="subtext">{{ formatTime(row.endedAt || row.expiresAt) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="104">
            <template slot-scope="{ row }">
              <el-tag size="mini" :type="statusTagType(row.subscriptionStatus || row.status)">
                {{ statusText(row.subscriptionStatus || row.status) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="剩余" width="82">
            <template slot-scope="{ row }">{{ row.remainingDays == null ? '-' : `${row.remainingDays} 天` }}</template>
          </el-table-column>
        </el-table>
      </el-card>

      <div class="detail-panel" v-loading="detailLoading">
        <div v-if="selectedTenant" class="tenant-context">
          <div class="context-head">
            <div>
              <span>租户 {{ selectedTenant.tenantId }}</span>
              <h2>{{ selectedTenant.tenantName || selectedTenant.name || `租户-${selectedTenant.tenantId}` }}</h2>
            </div>
            <el-tag :type="statusTagType(selectedTenant.subscriptionStatus || selectedTenant.status)">
              {{ statusText(selectedTenant.subscriptionStatus || selectedTenant.status) }}
            </el-tag>
          </div>

          <div class="metric-strip">
            <div>
              <span>当前套餐</span>
              <strong>{{ selectedTenant.planName || selectedTenant.planCode || '-' }}</strong>
            </div>
            <div>
              <span>内部账单</span>
              <strong>{{ internalBills.length }}</strong>
            </div>
            <div>
              <span>待跟进</span>
              <strong>{{ pendingFollowupCount }}</strong>
            </div>
            <div>
              <span>超限状态</span>
              <strong>{{ overLimitRows.length ? `${overLimitRows.length} 项` : '正常' }}</strong>
            </div>
          </div>

          <div class="section-line">
            <h3>用量明细</h3>
          </div>
          <el-table :data="usageRows" size="mini" border empty-text="暂无用量明细">
            <el-table-column prop="entitlementName" label="权益" min-width="150" />
            <el-table-column label="当前用量" width="110">
              <template slot-scope="{ row }">{{ row.usedValue }}{{ row.unit || '' }}</template>
            </el-table-column>
            <el-table-column label="限制值" width="110">
              <template slot-scope="{ row }">{{ row.limitValue }}{{ row.unit || '' }}</template>
            </el-table-column>
            <el-table-column label="处理建议" min-width="180">
              <template slot-scope="{ row }">
                <span v-if="isOverLimit(row)">升级套餐或申请短期豁免</span>
                <span v-else>无需处理</span>
              </template>
            </el-table-column>
          </el-table>

          <div class="section-line">
            <h3>内部账单</h3>
            <el-button size="mini" type="primary" :disabled="!canManageCommercialBilling" @click="openBillDialog">创建账单</el-button>
          </div>
          <el-table :data="internalBills" size="mini" border empty-text="暂无内部账单">
            <el-table-column prop="id" label="账单ID" width="86" />
            <el-table-column prop="planCode" label="套餐" width="100" />
            <el-table-column label="应收金额" width="112">
              <template slot-scope="{ row }">{{ formatCent(row.receivableAmountCent) }}</template>
            </el-table-column>
            <el-table-column label="账期" min-width="190">
              <template slot-scope="{ row }">{{ formatTime(row.periodStart) }} - {{ formatTime(row.periodEnd) }}</template>
            </el-table-column>
            <el-table-column label="状态" width="100">
              <template slot-scope="{ row }">{{ billStatusText(row.status) }}</template>
            </el-table-column>
            <el-table-column label="操作" width="210">
              <template slot-scope="{ row }">
                <el-button type="text" size="mini" :disabled="!canManageCommercialBilling || row.status !== 'pending_confirm'" @click="confirmBill(row)">确认</el-button>
                <el-button type="text" size="mini" :disabled="!canManageCommercialBilling || row.status === 'voided' || row.status === 'archived'" @click="voidBill(row)">作废</el-button>
                <el-button type="text" size="mini" :disabled="!canManageCommercialBilling || row.status !== 'pending_confirm'" @click="createPendingBillFollowup(row)">生成跟进</el-button>
              </template>
            </el-table-column>
          </el-table>

          <div class="section-line">
            <h3>商务跟进</h3>
            <el-button size="mini" type="primary" :disabled="!canManageCommercialBilling" @click="openFollowupDialog">记录跟进</el-button>
          </div>
          <el-table :data="followups" size="mini" border empty-text="暂无商务跟进">
            <el-table-column prop="followupType" label="类型" width="132" />
            <el-table-column prop="content" label="内容" min-width="190" />
            <el-table-column prop="pendingItems" label="待确认事项" min-width="180" />
            <el-table-column label="下一步时间" width="160">
              <template slot-scope="{ row }">{{ formatTime(row.nextFollowAt) }}</template>
            </el-table-column>
            <el-table-column label="待办" width="92">
              <template slot-scope="{ row }">{{ todoStatusText(row.todoStatus) }}</template>
            </el-table-column>
          </el-table>
        </div>
        <div v-else class="empty-detail">
          <i class="el-icon-s-data" />
          <span>选择左侧租户查看商业运营详情</span>
        </div>
      </div>
    </div>

    <el-dialog title="创建内部账单" :visible.sync="billDialogVisible" width="680px" @closed="resetBillDialog">
      <el-form :model="billForm" label-width="112px">
        <div class="form-grid">
          <el-form-item label="订阅ID">
            <el-input-number v-model="billForm.subscriptionId" :min="1" controls-position="right" />
          </el-form-item>
          <el-form-item label="账单状态">
            <el-select v-model="billForm.status">
              <el-option label="草稿" value="draft" />
              <el-option label="待确认" value="pending_confirm" />
            </el-select>
          </el-form-item>
          <el-form-item label="账期开始">
            <el-date-picker v-model="billForm.periodStart" type="datetime" value-format="yyyy-MM-ddTHH:mm:ss" />
          </el-form-item>
          <el-form-item label="账期结束">
            <el-date-picker v-model="billForm.periodEnd" type="datetime" value-format="yyyy-MM-ddTHH:mm:ss" />
          </el-form-item>
          <el-form-item label="套餐金额">
            <el-input-number v-model="billForm.planAmountCent" :min="0" :step="100" controls-position="right" />
          </el-form-item>
          <el-form-item label="折扣金额">
            <el-input-number v-model="billForm.discountCent" :min="0" :step="100" controls-position="right" />
          </el-form-item>
        </div>
        <el-form-item label="备注">
          <el-input v-model.trim="billForm.remark" type="textarea" :rows="3" maxlength="500" />
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button @click="billDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" :disabled="!canManageCommercialBilling" @click="submitBill">保存账单</el-button>
      </span>
    </el-dialog>

    <el-dialog title="记录商务跟进" :visible.sync="followupDialogVisible" width="680px" @closed="resetFollowupDialog">
      <el-form :model="followupForm" label-width="112px">
        <div class="form-grid">
          <el-form-item label="跟进类型">
            <el-select v-model="followupForm.followupType">
              <el-option label="订阅跟进" value="subscription_followup" />
              <el-option label="报价沟通" value="quote_communication" />
              <el-option label="折扣确认" value="discount_reason" />
              <el-option label="待办事项" value="pending_item" />
            </el-select>
          </el-form-item>
          <el-form-item label="下一步时间">
            <el-date-picker v-model="followupForm.nextFollowAt" type="datetime" value-format="yyyy-MM-ddTHH:mm:ss" />
          </el-form-item>
        </div>
        <el-form-item label="跟进内容">
          <el-input v-model.trim="followupForm.content" type="textarea" :rows="3" maxlength="1000" />
        </el-form-item>
        <el-form-item label="报价沟通">
          <el-input v-model.trim="followupForm.quoteCommunication" type="textarea" :rows="2" maxlength="500" />
        </el-form-item>
        <el-form-item label="折扣原因">
          <el-input v-model.trim="followupForm.discountReason" type="textarea" :rows="2" maxlength="500" />
        </el-form-item>
        <el-form-item label="待确认事项">
          <el-input v-model.trim="followupForm.pendingItems" type="textarea" :rows="2" maxlength="500" />
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button @click="followupDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" :disabled="!canManageCommercialBilling" @click="submitFollowup">保存跟进</el-button>
      </span>
    </el-dialog>
  </section>
</template>

<script>
import {
  confirmPlatformTenantInternalBill,
  createPlatformCommercialFollowup,
  createPlatformPendingBillFollowup,
  createPlatformTenantInternalBill,
  fetchPlatformCommercialBillingWorkbench,
  fetchPlatformCommercialFollowups,
  fetchPlatformTenantCommercialUsage,
  fetchPlatformTenantInternalBills,
  voidPlatformTenantInternalBill
} from '../api/platform'

// 创建筛选默认值，页面筛选只影响当前工作台列表展示。
function defaultFilters() {
  return {
    keyword: '',
    status: ''
  }
}

// 创建内部账单表单默认值，金额单位为分并由后端校验。
function defaultBillForm() {
  return {
    subscriptionId: null,
    periodStart: '',
    periodEnd: '',
    planAmountCent: 0,
    discountCent: 0,
    status: 'pending_confirm',
    remark: ''
  }
}

// 创建商务跟进表单默认值，跟进记录始终属于平台侧。
function defaultFollowupForm() {
  return {
    followupType: 'subscription_followup',
    content: '',
    quoteCommunication: '',
    discountReason: '',
    pendingItems: '',
    nextFollowAt: ''
  }
}

export default {
  name: 'PlatformCommercialBilling',
  data() {
    return {
      loading: false,
      detailLoading: false,
      submitting: false,
      requiredPermission: 'platform.tenant.manage',
      filters: defaultFilters(),
      subscriptions: [],
      selectedTenant: null,
      usageSummary: {},
      internalBills: [],
      followups: [],
      billDialogVisible: false,
      followupDialogVisible: false,
      billForm: defaultBillForm(),
      followupForm: defaultFollowupForm()
    }
  },
  computed: {
    // 判断当前平台用户是否具备商业运营动作权限，前端只做体验层控制。
    canManageCommercialBilling() {
      const user = this.$store.state.user || {}
      const permissions = Array.isArray(user.platformPermissions)
        ? user.platformPermissions
        : (Array.isArray(user.permissions) ? user.permissions : [])
      return permissions.length === 0 || permissions.indexOf(this.requiredPermission) >= 0 || user.roleCode === 'platform_admin'
    },
    // 根据状态和关键字筛选租户订阅，后端仍负责真实数据范围。
    filteredSubscriptions() {
      return this.subscriptions.filter(row => {
        const status = row.subscriptionStatus || row.status || ''
        const keyword = this.filters.keyword
        const matchesStatus = !this.filters.status || status === this.filters.status
        const matchesKeyword = !keyword
          || String(row.tenantId || '').indexOf(keyword) >= 0
          || String(row.planCode || '').indexOf(keyword) >= 0
        return matchesStatus && matchesKeyword
      })
    },
    // 用量明细由服务端统一口径返回，页面不自行扫描业务数据。
    usageRows() {
      return Array.isArray(this.usageSummary.rows) ? this.usageSummary.rows : []
    },
    // 超限状态从用量摘要派生，仅用于运营扫描和处理建议展示。
    overLimitRows() {
      return this.usageRows.filter(this.isOverLimit)
    },
    // 统计当前平台商业跟进待办数，便于运营快速扫描。
    pendingFollowupCount() {
      return this.followups.filter(row => row.todoStatus === 'pending').length
    }
  },
  async created() {
    await this.loadWorkbench()
  },
  methods: {
    // 加载商业运营工作台租户订阅列表，明细在选择租户后再加载。
    async loadWorkbench() {
      this.loading = true
      try {
        const response = await fetchPlatformCommercialBillingWorkbench(this.filters)
        const data = response.data.data || {}
        this.subscriptions = data.subscriptions || []
      } finally {
        this.loading = false
      }
    },
    // 前端筛选不触发服务端请求，复制对象即可触发计算属性更新。
    applyFilters() {
      this.filters = { ...this.filters }
    },
    // 选择租户后并行加载用量、内部账单和商务跟进，避免页面级阻塞。
    async openTenant(row) {
      this.selectedTenant = row
      this.usageSummary = {}
      this.internalBills = []
      this.followups = []
      this.detailLoading = true
      try {
        const [usageResponse, billResponse, followupResponse] = await Promise.all([
          fetchPlatformTenantCommercialUsage(row.tenantId),
          fetchPlatformTenantInternalBills(row.tenantId),
          fetchPlatformCommercialFollowups(row.tenantId)
        ])
        this.usageSummary = usageResponse.data.data || {}
        this.internalBills = billResponse.data.data || []
        this.followups = followupResponse.data.data || []
      } finally {
        this.detailLoading = false
      }
    },
    // 打开内部账单弹窗，并尽量用当前订阅和当前日期预填账期。
    openBillDialog() {
      if (!this.selectedTenant) {
        this.$message.warning('请先选择租户')
        return
      }
      this.billForm = {
        ...defaultBillForm(),
        subscriptionId: this.selectedTenant.id || this.selectedTenant.subscriptionId || null,
        periodStart: this.currentIsoTime(),
        periodEnd: this.selectedTenant.endedAt || ''
      }
      this.billDialogVisible = true
    },
    // 创建内部账单，租户号由路径传入，后端负责套餐、订阅和金额校验。
    async submitBill() {
      if (!this.billForm.subscriptionId || !this.billForm.periodStart || !this.billForm.periodEnd) {
        this.$message.warning('请完整填写订阅和账期')
        return
      }
      this.submitting = true
      try {
        await createPlatformTenantInternalBill(this.selectedTenant.tenantId, this.billForm)
        this.$message.success('内部账单已创建')
        this.billDialogVisible = false
        await this.refreshTenantDetail()
      } finally {
        this.submitting = false
      }
    },
    // 确认内部账单，原因由页面固定为商务确认口径，后端仍会写审计。
    async confirmBill(row) {
      await confirmPlatformTenantInternalBill(row.id, { reason: '平台商业运营确认内部应收金额' })
      this.$message.success('内部账单已确认')
      await this.refreshTenantDetail()
    },
    // 作废内部账单，保留明确原因供后端高风险审计。
    async voidBill(row) {
      await voidPlatformTenantInternalBill(row.id, { reason: '平台商业运营作废内部应收记录' })
      this.$message.success('内部账单已作废')
      await this.refreshTenantDetail()
    },
    // 打开商业跟进弹窗，跟进记录不会进入租户 CRM 客户跟进表。
    openFollowupDialog() {
      if (!this.selectedTenant) {
        this.$message.warning('请先选择租户')
        return
      }
      this.followupForm = {
        ...defaultFollowupForm(),
        nextFollowAt: this.currentIsoTime()
      }
      this.followupDialogVisible = true
    },
    // 保存平台商业跟进，后端负责拦截敏感凭据和外部支付信息。
    async submitFollowup() {
      if (!this.followupForm.content) {
        this.$message.warning('请输入跟进内容')
        return
      }
      this.submitting = true
      try {
        await createPlatformCommercialFollowup({
          ...this.followupForm,
          tenantId: this.selectedTenant.tenantId,
          subscriptionId: this.selectedTenant.id || this.selectedTenant.subscriptionId
        })
        this.$message.success('商务跟进已记录')
        this.followupDialogVisible = false
        await this.refreshTenantDetail()
      } finally {
        this.submitting = false
      }
    },
    // 为待确认内部账单生成平台跟进待办，便于商务后续确认账期和折扣。
    async createPendingBillFollowup(row) {
      await createPlatformPendingBillFollowup(row.id, {
        pendingItems: '确认账期、折扣原因和应收金额',
        nextFollowAt: this.currentIsoTime()
      })
      this.$message.success('账单跟进待办已生成')
      await this.refreshTenantDetail()
    },
    // 刷新当前租户明细，动作完成后保持列表上下文不变。
    async refreshTenantDetail() {
      if (this.selectedTenant) {
        await this.openTenant(this.selectedTenant)
      }
    },
    // 重置内部账单弹窗状态，避免跨租户复用旧输入。
    resetBillDialog() {
      this.billForm = defaultBillForm()
      this.submitting = false
    },
    // 重置商业跟进弹窗状态，避免跨租户复用旧输入。
    resetFollowupDialog() {
      this.followupForm = defaultFollowupForm()
      this.submitting = false
    },
    // 判断某一用量项是否超限，允许超限的权益不进入超限处理建议。
    isOverLimit(row) {
      return !row.allowOverage && Number(row.usedValue || 0) > Number(row.limitValue || 0)
    },
    formatTime(value) {
      return value ? String(value).replace('T', ' ') : '-'
    },
    formatCent(value) {
      return `¥${(Number(value || 0) / 100).toFixed(2)}`
    },
    statusText(status) {
      const labels = {
        trialing: '试用中',
        pending_formal: '待转正式',
        formal: '正式',
        suspended: '暂停',
        expired: '已到期',
        canceled: '已取消',
        archived: '已归档'
      }
      return labels[status] || status || '-'
    },
    statusTagType(status) {
      const types = {
        trialing: 'warning',
        pending_formal: 'warning',
        formal: 'success',
        suspended: 'danger',
        expired: 'danger',
        canceled: 'info',
        archived: 'info'
      }
      return types[status] || 'info'
    },
    billStatusText(status) {
      const labels = {
        draft: '草稿',
        pending_confirm: '待确认',
        confirmed: '已确认',
        voided: '已作废',
        archived: '已归档'
      }
      return labels[status] || status || '-'
    },
    todoStatusText(status) {
      const labels = {
        none: '无',
        pending: '待跟进',
        completed: '已完成',
        canceled: '已取消'
      }
      return labels[status] || status || '-'
    },
    currentIsoTime() {
      const now = new Date()
      const pad = value => String(value).padStart(2, '0')
      return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}T${pad(now.getHours())}:${pad(now.getMinutes())}:${pad(now.getSeconds())}`
    }
  }
}
</script>

<style scoped>
.platform-commercial-billing {
  min-width: 0;
}

.page-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.boundary-alert {
  margin-bottom: 14px;
}

.billing-layout {
  display: grid;
  grid-template-columns: minmax(320px, 0.88fr) minmax(0, 1.35fr);
  gap: 14px;
  align-items: start;
}

.tenant-panel {
  border: 1px solid #e5e7eb;
  border-radius: 8px;
}

.toolbar {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 130px;
  gap: 10px;
  margin-bottom: 14px;
}

.detail-panel {
  min-width: 0;
  padding: 16px;
  background: #ffffff;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
}

.context-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 14px;
  margin-bottom: 14px;
}

.context-head span {
  color: #64748b;
  font-size: 12px;
}

.context-head h2 {
  margin: 4px 0 0;
  color: #111827;
  font-size: 20px;
  line-height: 28px;
}

.metric-strip {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 10px;
  margin-bottom: 16px;
}

.metric-strip div {
  min-width: 0;
  padding: 10px;
  background: #f8fafc;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
}

.metric-strip span,
.subtext {
  display: block;
  color: #64748b;
  font-size: 12px;
  line-height: 18px;
}

.metric-strip strong {
  display: block;
  margin-top: 4px;
  color: #111827;
  font-size: 15px;
  line-height: 22px;
  overflow-wrap: anywhere;
}

.section-line {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin: 16px 0 10px;
}

.section-line h3 {
  margin: 0;
  color: #111827;
  font-size: 15px;
  line-height: 22px;
}

.form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  column-gap: 16px;
}

.empty-detail {
  display: flex;
  min-height: 460px;
  align-items: center;
  justify-content: center;
  flex-direction: column;
  gap: 10px;
  color: #94a3b8;
}

.empty-detail i {
  font-size: 30px;
}

@media (max-width: 1180px) {
  .billing-layout,
  .metric-strip,
  .toolbar,
  .form-grid {
    grid-template-columns: 1fr;
  }

  .page-actions,
  .context-head {
    align-items: stretch;
    flex-direction: column;
  }
}
</style>
