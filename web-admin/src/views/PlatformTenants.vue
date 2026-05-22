<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">平台管理后台</p>
        <h1>租户管理</h1>
      </div>
      <el-button type="primary" @click="createTenant">新增演示租户</el-button>
    </div>
    <el-table :data="tenants" stripe v-loading="loading">
      <el-table-column prop="name" label="企业" />
      <el-table-column prop="planName" label="套餐" />
      <el-table-column label="状态" width="110">
        <template slot-scope="{ row }">
          <el-tag :type="row.status === 'active' ? 'success' : 'info'" size="small">
            {{ statusText(row.status) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="statusReason" label="状态原因" min-width="180">
        <template slot-scope="{ row }">{{ row.statusReason || '-' }}</template>
      </el-table-column>
      <el-table-column prop="usage" label="客户使用量" />
      <el-table-column label="操作" width="300">
        <template slot-scope="{ row }">
          <el-button type="text" @click="openTenantDetail(row)">详情</el-button>
          <el-button type="text" @click="openManualSubscription(row)">调整套餐</el-button>
          <el-button
            v-if="row.status === 'active'"
            type="text"
            class="danger-action"
            :loading="statusLoading[row.tenantId]"
            @click="changeTenantStatus(row, 'inactive')"
          >
            停用
          </el-button>
          <el-button
            v-else
            type="text"
            :loading="statusLoading[row.tenantId]"
            @click="changeTenantStatus(row, 'active')"
          >
            启用
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog title="租户详情" :visible.sync="detailDialogVisible" width="720px" @closed="resetTenantDetail">
      <div v-loading="detailLoading">
        <el-descriptions v-if="tenantDetail" :column="2" border size="small">
          <el-descriptions-item label="企业名称">{{ tenantDetail.name }}</el-descriptions-item>
          <el-descriptions-item label="状态">{{ statusText(tenantDetail.status) }}</el-descriptions-item>
          <el-descriptions-item label="状态原因" :span="2">{{ tenantDetail.statusReason || '-' }}</el-descriptions-item>
          <el-descriptions-item label="行业">{{ tenantDetail.industry || '-' }}</el-descriptions-item>
          <el-descriptions-item label="规模">{{ tenantDetail.companySize || '-' }}</el-descriptions-item>
          <el-descriptions-item label="联系人">{{ tenantDetail.contactName || '-' }}</el-descriptions-item>
          <el-descriptions-item label="联系邮箱">{{ tenantDetail.contactEmail || '-' }}</el-descriptions-item>
          <el-descriptions-item label="当前套餐">{{ tenantDetail.subscription.planName }}</el-descriptions-item>
          <el-descriptions-item label="订阅来源">{{ tenantDetail.subscription.source }}</el-descriptions-item>
          <el-descriptions-item label="订阅到期状态">
            <el-tag :type="subscriptionExpiryTagType(tenantDetail.subscription.expiryStatus)" size="small">
              {{ expiryStatusText(tenantDetail.subscription.expiryStatus) }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="剩余天数">
            {{ tenantDetail.subscription.remainingDays === null || tenantDetail.subscription.remainingDays === undefined ? '-' : tenantDetail.subscription.remainingDays }}
          </el-descriptions-item>
          <el-descriptions-item label="到期时间">{{ tenantDetail.subscription.expiresAt || '-' }}</el-descriptions-item>
          <el-descriptions-item label="成员数">{{ tenantDetail.memberCount }}</el-descriptions-item>
          <el-descriptions-item label="客户容量">
            {{ tenantDetail.customerUsage }} / {{ tenantDetail.customerLimit }}
          </el-descriptions-item>
          <el-descriptions-item label="线索数">{{ tenantDetail.leadCount }}</el-descriptions-item>
          <el-descriptions-item label="地址">{{ tenantDetail.address || '-' }}</el-descriptions-item>
        </el-descriptions>

        <h3 class="detail-title">套餐变更预览</h3>
        <el-form :inline="true" :model="planChangeForm" size="small" class="plan-change-form">
          <el-form-item label="目标套餐">
            <el-select v-model="planChangeForm.targetPlanCode" placeholder="请选择套餐" class="plan-change-plan">
              <el-option
                v-for="plan in plans"
                :key="plan.code"
                :label="`${plan.name}（${plan.priceCent} 分）`"
                :value="plan.code"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="支付渠道">
            <el-select v-model="planChangeForm.channel" class="plan-change-channel">
              <el-option label="微信" value="wechat" />
              <el-option label="支付宝" value="alipay" />
              <el-option label="线下转账" value="offline" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button
              type="primary"
              :loading="planChangePreviewLoading"
              :disabled="!tenantDetail || !planChangeForm.targetPlanCode"
              @click="previewPlanChange"
            >
              预览
            </el-button>
          </el-form-item>
        </el-form>
        <el-alert
          v-if="planChangePreview"
          title="升级且需补差价时可创建订单"
          type="info"
          show-icon
          :closable="false"
          class="plan-change-tip"
        />
        <el-descriptions v-if="planChangePreview" :column="2" border size="small">
          <el-descriptions-item label="当前套餐">{{ planChangePreview.currentPlanName }}</el-descriptions-item>
          <el-descriptions-item label="目标套餐">{{ planChangePreview.targetPlanName }}</el-descriptions-item>
          <el-descriptions-item label="剩余天数">{{ planChangePreview.remainingDays }}</el-descriptions-item>
          <el-descriptions-item label="应补金额">{{ formatCent(planChangePreview.dueAmountCent) }}</el-descriptions-item>
          <el-descriptions-item label="生效策略">{{ effectivePolicyText(planChangePreview.effectivePolicy) }}</el-descriptions-item>
          <el-descriptions-item label="变更类型">{{ planChangeTypeText(planChangePreview.changeType) }}</el-descriptions-item>
          <el-descriptions-item label="账务说明" :span="2">{{ planChangePreview.accountingNote || '-' }}</el-descriptions-item>
        </el-descriptions>
        <div v-if="planChangePreview" class="plan-change-actions">
          <el-button
            type="success"
            size="small"
            :loading="upgradeOrderLoading"
            :disabled="!canCreateUpgradeOrder"
            @click="createUpgradeOrder"
          >
            创建升级差价订单
          </el-button>
        </div>

        <h3 class="detail-title">近期订单</h3>
        <el-table :data="tenantDetail ? tenantDetail.recentOrders : []" size="small" empty-text="暂无订单">
          <el-table-column prop="orderNo" label="订单号" min-width="140" />
          <el-table-column prop="planName" label="套餐" />
          <el-table-column prop="amountCent" label="金额（分）" width="100" />
          <el-table-column prop="status" label="状态" width="90" />
          <el-table-column prop="handlingStatus" label="处理状态" width="100" />
        </el-table>

        <h3 class="detail-title">状态变更历史</h3>
        <div class="status-history-toolbar">
          <el-select
            v-model="statusHistoryFilters.status"
            clearable
            placeholder="状态筛选"
            size="small"
            class="status-history-status-filter"
          >
            <el-option label="启用中" value="active" />
            <el-option label="已停用" value="inactive" />
          </el-select>
          <el-date-picker
            v-model="statusHistoryFilters.timeRange"
            type="datetimerange"
            size="small"
            start-placeholder="开始时间"
            end-placeholder="结束时间"
            value-format="yyyy-MM-dd HH:mm:ss"
            range-separator="至"
            class="status-history-time-filter"
          />
          <el-button size="small" type="primary" :loading="statusHistoryLoading" @click="queryTenantStatusHistory">查询</el-button>
          <el-button
            size="small"
            :disabled="statusHistoryLoading || statusHistoryExportLoading"
            @click="resetTenantStatusHistoryFilters"
          >
            重置
          </el-button>
          <el-button
            size="small"
            :loading="statusHistoryExportLoading"
            :disabled="statusHistoryLoading"
            @click="exportTenantStatusHistory"
          >
            导出
          </el-button>
        </div>
        <el-table
          :data="tenantStatusHistory"
          size="small"
          v-loading="statusHistoryLoading"
          empty-text="暂无状态变更记录"
        >
          <el-table-column prop="createdAt" label="时间" min-width="150" />
          <el-table-column prop="actionLabel" label="动作" width="110" />
          <el-table-column prop="detail" label="原因/详情" min-width="180">
            <template slot-scope="{ row }">{{ row.detail || '-' }}</template>
          </el-table-column>
          <el-table-column prop="actor" label="操作者" min-width="120">
            <template slot-scope="{ row }">{{ row.actor || '-' }}</template>
          </el-table-column>
        </el-table>
      </div>
      <span slot="footer">
        <el-button @click="detailDialogVisible = false">关闭</el-button>
      </span>
    </el-dialog>

    <el-dialog title="手动调整套餐" :visible.sync="manualDialogVisible" width="520px">
      <el-form ref="manualForm" :model="manualForm" :rules="manualRules" label-width="100px">
        <el-form-item label="企业">
          <el-input v-model="manualForm.tenantName" disabled />
        </el-form-item>
        <el-form-item label="目标套餐" prop="planCode">
          <el-select v-model="manualForm.planCode" placeholder="请选择套餐" style="width: 100%">
            <el-option
              v-for="plan in plans"
              :key="plan.code"
              :label="`${plan.name}（${plan.priceCent} 分）`"
              :value="plan.code"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="调整原因" prop="reason">
          <el-input
            v-model="manualForm.reason"
            type="textarea"
            :rows="3"
            maxlength="120"
            show-word-limit
            placeholder="例如：客户线下续费、补偿开通或运营调整"
          />
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button @click="manualDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="savingManual" @click="saveManualSubscription">确认调整</el-button>
      </span>
    </el-dialog>
  </section>
</template>

<script>
import {
  createPlatformTenant,
  exportPlatformTenantStatusHistory,
  fetchPlatformTenantDetail,
  fetchPlatformTenantStatusHistory,
  fetchPlatformPlans,
  fetchPlatformTenants,
  manualAdjustTenantSubscription,
  previewPlatformTenantPlanChange,
  createPlatformTenantUpgradeOrder,
  updatePlatformTenantStatus
} from '../api/platform'

// 生成租户状态历史筛选默认值，关闭或切换租户时避免沿用上一租户筛选条件。
function createDefaultStatusHistoryFilters() {
  return {
    status: '',
    timeRange: []
  }
}

// 统一状态历史响应结构，兼容后端直接返回数组或分页记录字段。
function normalizeStatusHistoryRecords(payload) {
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

// 按后端返回的文件名和内容生成 CSV 下载，内容由服务端完成敏感字段脱敏。
function downloadCsvFile(filename, content) {
  const blob = new Blob([`\uFEFF${content || ''}`], { type: 'text/csv;charset=utf-8;' })
  const url = window.URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename || 'platform-tenant-status-history.csv'
  link.click()
  window.URL.revokeObjectURL(url)
}

export default {
  name: 'PlatformTenants',
  data() {
    return {
      tenants: [],
      plans: [],
      loading: false,
      savingManual: false,
      statusLoading: {},
      detailDialogVisible: false,
      detailLoading: false,
      tenantDetail: null,
      currentDetailTenantId: null,
      statusHistoryLoading: false,
      statusHistoryExportLoading: false,
      tenantStatusHistory: [],
      statusHistoryFilters: createDefaultStatusHistoryFilters(),
      planChangePreviewLoading: false,
      upgradeOrderLoading: false,
      planChangePreview: null,
      planChangeForm: {
        targetPlanCode: '',
        channel: 'wechat'
      },
      manualDialogVisible: false,
      manualForm: {
        tenantId: null,
        tenantName: '',
        planCode: '',
        reason: ''
      },
      manualRules: {
        planCode: [{ required: true, message: '请选择目标套餐', trigger: 'change' }],
        reason: [{ required: true, message: '请输入调整原因', trigger: 'blur' }]
      }
    }
  },
  computed: {
    // 只有升级且服务端计算出应补金额时才允许创建差价订单，降级和无变化只展示账务说明。
    canCreateUpgradeOrder() {
      return this.planChangePreview &&
        this.planChangePreview.changeType === 'upgrade' &&
        Number(this.planChangePreview.dueAmountCent || 0) > 0 &&
        this.planChangeForm.targetPlanCode
    }
  },
  async created() {
    await Promise.all([this.loadTenants(), this.loadPlans()])
  },
  methods: {
    // 加载平台租户列表，只有平台角色可以访问该接口。
    async loadTenants() {
      this.loading = true
      try {
        const response = await fetchPlatformTenants()
        this.tenants = response.data.data
      } finally {
        this.loading = false
      }
    },
    // 加载平台套餐列表，手动调整订阅时只能选择服务端真实套餐定义。
    async loadPlans() {
      const response = await fetchPlatformPlans()
      this.plans = response.data.data
    },
    // 创建演示租户，模拟平台运营新增企业客户。
    async createTenant() {
      await createPlatformTenant({
        name: `演示租户${this.tenants.length + 1}`,
        planCode: 'basic'
      })
      await this.loadTenants()
    },
    // 将租户启停用操作显式交给平台运营触发，后端负责校验平台角色并记录审计。
    async changeTenantStatus(row, status) {
      const actionText = status === 'active' ? '启用' : '停用'
      let statusReason = ''
      try {
        const result = await this.$prompt(`请输入${actionText}企业「${row.name}」的原因`, '租户状态确认', {
          confirmButtonText: actionText,
          cancelButtonText: '取消',
          inputType: 'textarea',
          inputPlaceholder: status === 'active' ? '例如：客户续费后恢复服务' : '例如：客户长期欠费，暂停服务',
          inputValidator: value => {
            if (!value || !value.trim()) {
              return '请输入状态变更原因'
            }
            if (value.trim().length > 120) {
              return '状态变更原因不能超过 120 个字符'
            }
            return true
          },
          type: status === 'active' ? 'info' : 'warning'
        })
        statusReason = result.value.trim()
      } catch (error) {
        return
      }
      this.$set(this.statusLoading, row.tenantId, true)
      try {
        await updatePlatformTenantStatus(row.tenantId, { status, statusReason })
        this.$message.success(`租户已${actionText}`)
        await this.loadTenants()
      } finally {
        this.$set(this.statusLoading, row.tenantId, false)
      }
    },
    // 将后端状态码转换为平台运营可读文本，避免直接展示内部枚举。
    statusText(status) {
      return status === 'active' ? '启用中' : '已停用'
    },
    // 将订阅到期状态转换为运营可读文案，避免页面直接暴露后端枚举。
    expiryStatusText(status) {
      const textMap = {
        active: '未到期',
        expiringSoon: '即将到期',
        expired: '已到期',
        unknown: '待核对'
      }
      return textMap[status] || '待核对'
    },
    // 根据订阅到期状态选择标签类型，帮助运营快速识别已到期和即将到期租户。
    subscriptionExpiryTagType(status) {
      const typeMap = {
        active: 'success',
        expiringSoon: 'warning',
        expired: 'danger',
        unknown: 'info'
      }
      return typeMap[status] || 'info'
    },
    // 打开租户详情弹窗，详情数据来自平台真实聚合接口，避免列表字段不足影响运营判断。
    async openTenantDetail(row) {
      this.resetTenantDetail()
      const tenantId = row.tenantId
      this.currentDetailTenantId = tenantId
      this.detailDialogVisible = true
      this.detailLoading = true
      try {
        const [detailResponse] = await Promise.all([
          fetchPlatformTenantDetail(row.tenantId),
          this.loadTenantStatusHistory(tenantId)
        ])
        if (this.currentDetailTenantId === tenantId) {
          this.tenantDetail = detailResponse.data.data
        }
      } finally {
        if (this.currentDetailTenantId === tenantId) {
          this.detailLoading = false
        }
      }
    },
    // 加载租户状态变更历史，只展示后端返回的脱敏审计字段，避免暴露敏感信息。
    async loadTenantStatusHistory(tenantId) {
      this.statusHistoryLoading = true
      try {
        const response = await fetchPlatformTenantStatusHistory(tenantId, this.buildStatusHistoryParams())
        if (this.currentDetailTenantId === tenantId) {
          this.tenantStatusHistory = normalizeStatusHistoryRecords(response.data.data)
        }
      } finally {
        if (this.currentDetailTenantId === tenantId) {
          this.statusHistoryLoading = false
        }
      }
    },
    // 将状态历史筛选条件转换为后端约定参数，空值交给请求层忽略。
    buildStatusHistoryParams() {
      const range = Array.isArray(this.statusHistoryFilters.timeRange) ? this.statusHistoryFilters.timeRange : []
      return {
        status: this.statusHistoryFilters.status || undefined,
        startTime: range[0] || undefined,
        endTime: range[1] || undefined
      }
    },
    // 按当前筛选条件刷新当前租户的状态变更历史。
    async queryTenantStatusHistory() {
      if (!this.currentDetailTenantId) {
        return
      }
      await this.loadTenantStatusHistory(this.currentDetailTenantId)
    },
    // 清空状态历史筛选条件并重新加载当前租户历史。
    async resetTenantStatusHistoryFilters() {
      this.statusHistoryFilters = createDefaultStatusHistoryFilters()
      await this.queryTenantStatusHistory()
    },
    // 按当前筛选条件导出租户状态历史，下载内容来自后端脱敏 CSV。
    async exportTenantStatusHistory() {
      if (!this.currentDetailTenantId) {
        return
      }
      this.statusHistoryExportLoading = true
      try {
        const response = await exportPlatformTenantStatusHistory(this.currentDetailTenantId, this.buildStatusHistoryParams())
        const exportResult = response.data.data || {}
        downloadCsvFile(exportResult.filename, exportResult.content)
        this.$message.success(`已导出 ${exportResult.count || 0} 条状态变更历史`)
      } finally {
        this.statusHistoryExportLoading = false
      }
    },
    // 清理租户详情弹窗状态，避免重新打开时短暂展示上一租户的状态历史。
    resetTenantDetail() {
      this.tenantDetail = null
      this.currentDetailTenantId = null
      this.tenantStatusHistory = []
      this.statusHistoryFilters = createDefaultStatusHistoryFilters()
      this.planChangePreview = null
      this.planChangeForm = {
        targetPlanCode: '',
        channel: 'wechat'
      }
      this.detailLoading = false
      this.statusHistoryLoading = false
      this.statusHistoryExportLoading = false
      this.planChangePreviewLoading = false
      this.upgradeOrderLoading = false
    },
    // 请求服务端预览套餐变更金额，前端只提交目标套餐，避免页面报价影响账务结果。
    async previewPlanChange() {
      if (!this.currentDetailTenantId || !this.planChangeForm.targetPlanCode) {
        return
      }
      this.planChangePreviewLoading = true
      try {
        const response = await previewPlatformTenantPlanChange(this.currentDetailTenantId, {
          targetPlanCode: this.planChangeForm.targetPlanCode
        })
        this.planChangePreview = response.data.data
      } finally {
        this.planChangePreviewLoading = false
      }
    },
    // 创建升级差价订单时只提交目标套餐和渠道，金额继续由后端按预览规则重新计算。
    async createUpgradeOrder() {
      if (!this.canCreateUpgradeOrder) {
        return
      }
      this.upgradeOrderLoading = true
      try {
        await createPlatformTenantUpgradeOrder(this.currentDetailTenantId, {
          targetPlanCode: this.planChangeForm.targetPlanCode,
          channel: this.planChangeForm.channel
        })
        this.$message.success('升级差价订单已创建')
        await this.openTenantDetail({ tenantId: this.currentDetailTenantId })
      } finally {
        this.upgradeOrderLoading = false
      }
    },
    // 将金额分转换为运营可读的元金额，服务端仍以分作为唯一账务单位。
    formatCent(amountCent) {
      const cent = Number(amountCent || 0)
      return `￥${(cent / 100).toFixed(2)}`
    },
    // 将套餐变更类型转换为运营文案，避免直接展示内部枚举。
    planChangeTypeText(changeType) {
      const textMap = {
        upgrade: '升级',
        downgrade: '降级',
        same: '无变化'
      }
      return textMap[changeType] || '待核对'
    },
    // 将生效策略转换为运营可读文案。
    effectivePolicyText(policy) {
      const textMap = {
        immediate: '立即生效',
        next_cycle: '到期后生效'
      }
      return textMap[policy] || policy || '-'
    },
    // 打开手动调整弹窗，操作必须记录原因以便后续审计追踪。
    openManualSubscription(row) {
      this.manualForm = {
        tenantId: row.tenantId,
        tenantName: row.name,
        planCode: row.planCode || '',
        reason: ''
      }
      this.manualDialogVisible = true
      this.$nextTick(() => {
        if (this.$refs.manualForm) {
          this.$refs.manualForm.clearValidate()
        }
      })
    },
    // 保存手动套餐调整，后端会真实写入订阅表并记录审计日志。
    async saveManualSubscription() {
      await this.$refs.manualForm.validate()
      this.savingManual = true
      try {
        await manualAdjustTenantSubscription(this.manualForm.tenantId, {
          planCode: this.manualForm.planCode,
          reason: this.manualForm.reason
        })
        this.$message.success('租户套餐已调整')
        this.manualDialogVisible = false
        await this.loadTenants()
      } finally {
        this.savingManual = false
      }
    }
  }
}
</script>

<style scoped>
.danger-action {
  color: #f56c6c;
}

.detail-title {
  margin: 18px 0 10px;
  font-size: 15px;
}

.status-history-toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 10px;
}

.status-history-status-filter {
  width: 130px;
}

.status-history-time-filter {
  width: 330px;
}

.plan-change-form {
  margin-bottom: 8px;
}

.plan-change-plan {
  width: 190px;
}

.plan-change-channel {
  width: 120px;
}

.plan-change-tip {
  margin-bottom: 10px;
}

.plan-change-actions {
  margin-top: 10px;
}
</style>
