<template>
  <section class="commercial-subscriptions">
    <div class="page-head">
      <div>
        <p class="eyebrow">平台管理后台</p>
        <h1>订阅管理</h1>
      </div>
      <el-button icon="el-icon-refresh" :loading="loading" @click="loadSubscriptions">刷新</el-button>
    </div>

    <el-alert
      class="boundary-alert"
      title="本轮不支持在线支付，仅维护内部订阅状态、权益用量、到期提醒和状态历史。"
      type="warning"
      :closable="false"
      show-icon
    />

    <div class="subscription-layout">
      <el-card shadow="never" class="subscription-list">
        <div class="toolbar">
          <el-select v-model="filters.status" clearable size="small" placeholder="订阅状态" @change="applyFilters">
            <el-option label="试用中" value="trialing" />
            <el-option label="待转正式" value="pending_formal" />
            <el-option label="正式" value="formal" />
            <el-option label="暂停" value="suspended" />
            <el-option label="已到期" value="expired" />
            <el-option label="已取消" value="canceled" />
          </el-select>
          <el-input
            v-model.trim="filters.keyword"
            class="keyword-input"
            size="small"
            clearable
            placeholder="租户ID或套餐编码"
            @clear="applyFilters"
            @keyup.enter.native="applyFilters"
          />
        </div>

        <el-table
          v-loading="loading"
          :data="filteredSubscriptions"
          stripe
          row-key="tenantId"
          empty-text="暂无订阅记录"
          @row-click="openTenantDetail"
        >
          <el-table-column prop="tenantId" label="租户ID" width="92" />
          <el-table-column label="当前套餐" min-width="130">
            <template slot-scope="{ row }">{{ row.planName || row.planCode || '-' }}</template>
          </el-table-column>
          <el-table-column label="订阅状态" width="112">
            <template slot-scope="{ row }">
              <el-tag size="mini" :type="subscriptionStatusTagType(row.status || row.subscriptionStatus)">
                {{ subscriptionStatusText(row.status || row.subscriptionStatus) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="到期时间" min-width="160">
            <template slot-scope="{ row }">{{ formatTime(row.endedAt || row.expiresAt) }}</template>
          </el-table-column>
          <el-table-column label="剩余天数" width="100">
            <template slot-scope="{ row }">{{ row.remainingDays == null ? '-' : row.remainingDays }}</template>
          </el-table-column>
          <el-table-column label="操作" width="110">
            <template slot-scope="{ row }">
              <el-button type="text" size="small" @click.stop="openTenantDetail(row)">详情</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-card>

      <el-card shadow="never" class="subscription-detail" v-loading="detailLoading">
        <div v-if="selectedTenant" class="detail-content">
          <div class="detail-head">
            <div>
              <span class="detail-label">租户 {{ selectedTenant.tenantId }}</span>
              <h2>{{ tenantDetail.name || selectedTenant.tenantName || `租户-${selectedTenant.tenantId}` }}</h2>
            </div>
            <div class="detail-actions">
              <el-button size="mini" type="primary" @click="openConvertDialog">试用转正式</el-button>
              <el-button size="mini" @click="openStatusDialog('suspended')">暂停</el-button>
              <el-button size="mini" @click="openStatusDialog('formal')">恢复</el-button>
              <el-button size="mini" type="danger" plain @click="openStatusDialog('canceled')">取消</el-button>
            </div>
          </div>

          <div class="summary-grid">
            <div>
              <span>当前套餐</span>
              <strong>{{ currentSubscription.planName || currentSubscription.planCode || selectedTenant.planCode || '-' }}</strong>
            </div>
            <div>
              <span>订阅状态</span>
              <strong>{{ subscriptionStatusText(currentSubscription.status || selectedTenant.status || selectedTenant.subscriptionStatus) }}</strong>
            </div>
            <div>
              <span>到期时间</span>
              <strong>{{ formatTime(currentSubscription.endedAt || currentSubscription.expiresAt || selectedTenant.endedAt) }}</strong>
            </div>
            <div>
              <span>到期提醒</span>
              <strong>{{ formatTime(currentSubscription.renewalReminderAt || selectedTenant.renewalReminderAt) }}</strong>
            </div>
          </div>

          <div class="section-line">
            <h3>权益用量</h3>
          </div>
          <div class="usage-list">
            <div v-for="item in usageRows" :key="item.label">
              <span>{{ item.label }}</span>
              <strong>{{ item.used }} / {{ item.limit }}{{ item.unit }}</strong>
              <el-progress :percentage="usagePercent(item)" :stroke-width="8" :show-text="false" />
            </div>
          </div>

          <div class="section-line">
            <h3>状态历史</h3>
          </div>
          <el-table :data="historyRows" size="mini" border empty-text="暂无状态历史">
            <el-table-column label="变更时间" min-width="150">
              <template slot-scope="{ row }">{{ formatTime(row.changedAt) }}</template>
            </el-table-column>
            <el-table-column label="原状态" width="100">
              <template slot-scope="{ row }">{{ subscriptionStatusText(row.fromStatus) }}</template>
            </el-table-column>
            <el-table-column label="新状态" width="100">
              <template slot-scope="{ row }">{{ subscriptionStatusText(row.toStatus) }}</template>
            </el-table-column>
            <el-table-column prop="reason" label="原因" min-width="180" />
          </el-table>
        </div>
        <div v-else class="empty-detail">
          <i class="el-icon-document" />
          <span>选择左侧订阅查看详情</span>
        </div>
      </el-card>
    </div>

    <el-dialog title="试用转正式" :visible.sync="convertDialogVisible" width="640px" @closed="resetConvertDialog">
      <el-form :model="convertForm" label-width="120px">
        <el-form-item label="租户">
          <span>{{ selectedTenant ? selectedTenant.tenantId : '-' }}</span>
        </el-form-item>
        <el-form-item label="正式套餐">
          <el-input v-model.trim="convertForm.planCode" maxlength="32" placeholder="请输入正式套餐编码" />
        </el-form-item>
        <el-form-item label="开始时间">
          <el-date-picker v-model="convertForm.startedAt" type="datetime" value-format="yyyy-MM-ddTHH:mm:ss" />
        </el-form-item>
        <el-form-item label="结束时间">
          <el-date-picker v-model="convertForm.endedAt" type="datetime" value-format="yyyy-MM-ddTHH:mm:ss" />
        </el-form-item>
        <el-form-item label="到期提醒">
          <el-date-picker v-model="convertForm.renewalReminderAt" type="datetime" value-format="yyyy-MM-ddTHH:mm:ss" />
        </el-form-item>
        <el-form-item label="商务备注">
          <el-input v-model.trim="convertForm.remark" type="textarea" :rows="3" maxlength="500" />
        </el-form-item>
        <el-form-item label="转正式原因">
          <el-input v-model.trim="convertForm.reason" type="textarea" :rows="3" maxlength="500" />
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button @click="convertDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="actionSubmitting" @click="submitConvert">确认转正式</el-button>
      </span>
    </el-dialog>

    <el-dialog :title="`${subscriptionStatusText(statusForm.status)}订阅`" :visible.sync="statusDialogVisible" width="520px" @closed="resetStatusDialog">
      <el-form :model="statusForm" label-width="100px">
        <el-form-item label="目标状态">
          <el-tag :type="subscriptionStatusTagType(statusForm.status)">{{ subscriptionStatusText(statusForm.status) }}</el-tag>
        </el-form-item>
        <el-form-item label="原因">
          <el-input v-model.trim="statusForm.reason" type="textarea" :rows="4" maxlength="500" placeholder="请输入本次状态变更原因" />
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button @click="statusDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="actionSubmitting" @click="submitStatusChange">保存</el-button>
      </span>
    </el-dialog>
  </section>
</template>

<script>
import {
  convertPlatformTenantSubscriptionToFormal,
  fetchPlatformCommercialSubscriptionHistory,
  fetchPlatformCommercialSubscriptions,
  fetchPlatformTenantDetail,
  updatePlatformCommercialSubscriptionStatus
} from '../api/platform'

// 构造订阅筛选默认值，筛选仅在前端收敛当前列表展示。
function defaultFilters() {
  return {
    status: '',
    keyword: ''
  }
}

// 构造试用转正式表单默认值，时间由平台运营按线下商务结果填写。
function defaultConvertForm() {
  return {
    planCode: '',
    startedAt: '',
    endedAt: '',
    renewalReminderAt: '',
    remark: '',
    reason: ''
  }
}

// 构造状态变更表单默认值，原因必填以满足后端审计要求。
function defaultStatusForm() {
  return {
    status: '',
    reason: ''
  }
}

export default {
  name: 'PlatformCommercialSubscriptions',
  data() {
    return {
      loading: false,
      detailLoading: false,
      actionSubmitting: false,
      filters: defaultFilters(),
      subscriptions: [],
      selectedTenant: null,
      tenantDetail: {},
      historyRows: [],
      convertDialogVisible: false,
      statusDialogVisible: false,
      convertForm: defaultConvertForm(),
      statusForm: defaultStatusForm()
    }
  },
  computed: {
    // 根据状态和关键字过滤订阅列表，服务端仍负责真实权限和范围控制。
    filteredSubscriptions() {
      return this.subscriptions.filter(row => {
        const status = row.status || row.subscriptionStatus || ''
        const keyword = this.filters.keyword
        const matchesStatus = !this.filters.status || status === this.filters.status
        const matchesKeyword = !keyword
          || String(row.tenantId || '').indexOf(keyword) >= 0
          || String(row.planCode || '').indexOf(keyword) >= 0
        return matchesStatus && matchesKeyword
      })
    },
    // 读取当前选中租户的订阅摘要，详情接口缺失时回退列表行。
    currentSubscription() {
      return this.tenantDetail.subscription || this.selectedTenant || {}
    },
    // 生成权益用量行，优先使用租户详情中的聚合字段。
    usageRows() {
      return [
        {
          label: '成员数',
          used: this.numberValue(this.tenantDetail.memberCount),
          limit: this.numberValue(this.tenantDetail.memberLimit || this.currentSubscription.memberLimit),
          unit: '人'
        },
        {
          label: '客户数',
          used: this.numberValue(this.tenantDetail.customerUsage),
          limit: this.numberValue(this.tenantDetail.customerLimit),
          unit: '个'
        },
        {
          label: '线索数',
          used: this.numberValue(this.tenantDetail.leadCount),
          limit: this.numberValue(this.tenantDetail.leadLimit || this.currentSubscription.leadLimit),
          unit: '条'
        }
      ]
    }
  },
  async created() {
    await this.loadSubscriptions()
  },
  methods: {
    // 加载平台正式商用订阅列表，列表只展示内部订阅字段。
    async loadSubscriptions() {
      this.loading = true
      try {
        const response = await fetchPlatformCommercialSubscriptions()
        this.subscriptions = response.data.data || []
      } finally {
        this.loading = false
      }
    },
    // 前端筛选不需要请求服务端，复制筛选对象即可触发列表重新计算。
    applyFilters() {
      this.filters = { ...this.filters }
    },
    // 打开租户订阅详情，同时读取租户聚合用量和订阅状态历史。
    async openTenantDetail(row) {
      this.selectedTenant = row
      this.tenantDetail = {}
      this.historyRows = []
      this.detailLoading = true
      try {
        const detailResponse = await fetchPlatformTenantDetail(row.tenantId)
        this.tenantDetail = detailResponse.data.data || {}
        const historyResponse = await fetchPlatformCommercialSubscriptionHistory(row.tenantId)
        this.historyRows = historyResponse.data.data || []
      } finally {
        this.detailLoading = false
      }
    },
    // 打开试用转正式弹窗，并用当前订阅信息预填套餐和提醒字段。
    openConvertDialog() {
      if (!this.selectedTenant) {
        this.$message.warning('请先选择租户')
        return
      }
      this.convertForm = {
        ...defaultConvertForm(),
        planCode: this.currentSubscription.planCode || this.selectedTenant.planCode || '',
        startedAt: this.currentIsoTime(),
        endedAt: '',
        renewalReminderAt: this.currentSubscription.renewalReminderAt || '',
        remark: this.currentSubscription.remark || ''
      }
      this.convertDialogVisible = true
    },
    // 打开订阅状态变更弹窗，暂停、恢复和取消共用同一接口。
    openStatusDialog(status) {
      if (!this.selectedTenant) {
        this.$message.warning('请先选择租户')
        return
      }
      this.statusForm = {
        status,
        reason: ''
      }
      this.statusDialogVisible = true
    },
    // 提交试用转正式请求，后端会校验验收门禁、套餐和状态历史。
    async submitConvert() {
      if (!this.convertForm.planCode || !this.convertForm.startedAt || !this.convertForm.endedAt || !this.convertForm.reason || !this.convertForm.remark) {
        this.$message.warning('请完整填写套餐、周期、商务备注和转正式原因')
        return
      }
      this.actionSubmitting = true
      try {
        await convertPlatformTenantSubscriptionToFormal(this.selectedTenant.tenantId, this.convertForm)
        this.$message.success('租户已转为正式订阅')
        this.convertDialogVisible = false
        await this.refreshSelectedTenant()
      } finally {
        this.actionSubmitting = false
      }
    },
    // 提交暂停、恢复或取消状态变更，原因会进入订阅状态历史。
    async submitStatusChange() {
      if (!this.statusForm.reason) {
        this.$message.warning('请输入状态变更原因')
        return
      }
      this.actionSubmitting = true
      try {
        await updatePlatformCommercialSubscriptionStatus(this.selectedTenant.tenantId, this.statusForm)
        this.$message.success('订阅状态已更新')
        this.statusDialogVisible = false
        await this.refreshSelectedTenant()
      } finally {
        this.actionSubmitting = false
      }
    },
    // 刷新当前租户详情和订阅列表，保证操作后状态历史立即更新。
    async refreshSelectedTenant() {
      const tenant = this.selectedTenant
      await this.loadSubscriptions()
      if (tenant) {
        const next = this.subscriptions.find(row => row.tenantId === tenant.tenantId) || tenant
        await this.openTenantDetail(next)
      }
    },
    // 重置试用转正式弹窗状态，避免上次输入影响下一次操作。
    resetConvertDialog() {
      this.convertForm = defaultConvertForm()
      this.actionSubmitting = false
    },
    // 重置状态变更弹窗状态，避免重复提交旧原因。
    resetStatusDialog() {
      this.statusForm = defaultStatusForm()
      this.actionSubmitting = false
    },
    // 格式化时间字段，空值统一展示短横线。
    formatTime(value) {
      if (!value) {
        return '-'
      }
      return String(value).replace('T', ' ')
    },
    // 将订阅状态转换为中文展示。
    subscriptionStatusText(status) {
      const labels = {
        active: '启用',
        trialing: '试用中',
        pending_formal: '待转正式',
        formal: '正式',
        suspended: '暂停',
        expired: '已到期',
        canceled: '已取消',
        archived: '已归档',
        inactive: '未开通'
      }
      return labels[status] || status || '-'
    },
    // 将订阅状态转换为 Element 标签类型，帮助运营快速扫描风险状态。
    subscriptionStatusTagType(status) {
      const types = {
        active: 'success',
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
    // 计算用量进度百分比，限额为空时按 0 处理避免进度条异常。
    usagePercent(item) {
      if (!item.limit) {
        return 0
      }
      return Math.min(100, Math.round((item.used / item.limit) * 100))
    },
    // 将接口数值安全转换为数字，避免空字段影响用量展示。
    numberValue(value) {
      const number = Number(value)
      return Number.isNaN(number) ? 0 : number
    },
    // 生成 Element DatePicker 可识别的本地 ISO 时间字符串。
    currentIsoTime() {
      const now = new Date()
      const pad = value => String(value).padStart(2, '0')
      return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}T${pad(now.getHours())}:${pad(now.getMinutes())}:${pad(now.getSeconds())}`
    }
  }
}
</script>

<style scoped>
.commercial-subscriptions {
  min-width: 0;
}

.boundary-alert {
  margin-bottom: 14px;
}

.subscription-layout {
  display: grid;
  grid-template-columns: minmax(0, 1.15fr) minmax(360px, 0.85fr);
  gap: 14px;
  align-items: start;
}

.subscription-list,
.subscription-detail {
  border: 1px solid #e5e7eb;
  border-radius: 8px;
}

.toolbar {
  display: flex;
  gap: 10px;
  margin-bottom: 14px;
  flex-wrap: wrap;
}

.keyword-input {
  width: 210px;
}

.detail-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
}

.detail-head h2 {
  margin: 4px 0 0;
  color: #111827;
  font-size: 20px;
  line-height: 28px;
}

.detail-label {
  color: #64748b;
  font-size: 12px;
}

.detail-actions {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
  justify-content: flex-end;
}

.summary-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
  margin-bottom: 16px;
}

.summary-grid div,
.usage-list div {
  min-width: 0;
  padding: 10px;
  background: #f8fafc;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
}

.summary-grid span,
.usage-list span {
  display: block;
  color: #64748b;
  font-size: 12px;
  line-height: 18px;
}

.summary-grid strong,
.usage-list strong {
  display: block;
  margin-top: 4px;
  color: #111827;
  font-size: 14px;
  line-height: 20px;
  word-break: break-word;
}

.section-line {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: 14px 0 10px;
}

.section-line h3 {
  margin: 0;
  color: #111827;
  font-size: 15px;
  line-height: 22px;
}

.usage-list {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;
}

.empty-detail {
  display: flex;
  min-height: 320px;
  align-items: center;
  justify-content: center;
  flex-direction: column;
  gap: 10px;
  color: #94a3b8;
}

.empty-detail i {
  font-size: 28px;
}

@media (max-width: 1100px) {
  .subscription-layout,
  .summary-grid,
  .usage-list {
    grid-template-columns: 1fr;
  }

  .detail-head {
    flex-direction: column;
  }

  .detail-actions {
    justify-content: flex-start;
  }
}
</style>
