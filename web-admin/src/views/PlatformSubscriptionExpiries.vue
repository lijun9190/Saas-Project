<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">平台管理后台</p>
        <h1>订阅到期</h1>
      </div>
    </div>

    <el-card shadow="never" class="expiry-card">
      <div class="toolbar">
        <el-select v-model="filters.expiryStatus" clearable placeholder="到期状态" size="small" @change="loadSubscriptions">
          <el-option label="已到期" value="expired" />
          <el-option label="即将到期" value="expiringSoon" />
          <el-option label="待核对" value="unknown" />
          <el-option label="未到期" value="active" />
        </el-select>
        <el-input
          v-model.trim="filters.planCode"
          clearable
          placeholder="套餐编码"
          size="small"
          class="filter-input"
          @clear="loadSubscriptions"
          @keyup.enter.native="loadSubscriptions"
        />
        <el-input
          v-model.trim="filters.keyword"
          clearable
          placeholder="租户名称或编号"
          size="small"
          class="keyword-input"
          @clear="loadSubscriptions"
          @keyup.enter.native="loadSubscriptions"
        />
        <el-button size="small" @click="resetFilters">重置</el-button>
        <el-button size="small" :loading="exporting" @click="exportSubscriptions">导出</el-button>
        <el-button
          size="small"
          type="primary"
          :disabled="selectedSubscriptions.length === 0"
          @click="openBatchReminderDialog"
        >
          批量提醒
        </el-button>
      </div>

      <el-table
        v-loading="loading"
        :data="subscriptions"
        stripe
        empty-text="暂无订阅到期记录"
        @selection-change="handleSelectionChange"
      >
        <el-table-column type="selection" width="48" />
        <el-table-column prop="tenantId" label="租户ID" width="90" />
        <el-table-column prop="tenantName" label="租户名称" min-width="150" />
        <el-table-column prop="tenantStatus" label="租户状态" width="110">
          <template slot-scope="{ row }">{{ tenantStatusText(row.tenantStatus) }}</template>
        </el-table-column>
        <el-table-column prop="planName" label="套餐" min-width="120">
          <template slot-scope="{ row }">{{ row.planName || row.planCode || '-' }}</template>
        </el-table-column>
        <el-table-column prop="expiryStatus" label="到期状态" width="120">
          <template slot-scope="{ row }">
            <el-tag size="mini" :type="subscriptionExpiryTagType(row.expiryStatus)">
              {{ expiryStatusText(row.expiryStatus) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="remainingDays" label="剩余天数" width="110">
          <template slot-scope="{ row }">{{ row.remainingDays === null || row.remainingDays === undefined ? '-' : row.remainingDays }}</template>
        </el-table-column>
        <el-table-column prop="expiresAt" label="到期时间" min-width="170">
          <template slot-scope="{ row }">{{ row.expiresAt || '-' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="170">
          <template slot-scope="{ row }">
            <el-button type="text" size="small" @click="openReminderDialog(row)">记录提醒</el-button>
            <el-button type="text" size="small" @click="openReminderHistoryDialog(row)">提醒历史</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog title="记录提醒" :visible.sync="reminderDialogVisible" width="520px" @closed="resetReminderDialog">
      <el-form :model="reminderForm" label-width="96px">
        <el-form-item label="提醒租户">
          <span>{{ currentReminderTenant ? currentReminderTenant.tenantName : '-' }}</span>
        </el-form-item>
        <el-form-item label="提醒方式">
          <el-select v-model="reminderForm.remindChannel" placeholder="提醒方式" style="width: 100%">
            <el-option label="人工记录" value="manual" />
            <el-option label="电话" value="phone" />
            <el-option label="微信" value="wechat" />
            <el-option label="邮件" value="email" />
          </el-select>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model.trim="reminderForm.note" type="textarea" :rows="4" placeholder="记录本次提醒结果" />
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button @click="reminderDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="reminderSubmitting" @click="submitReminder">保存</el-button>
      </span>
    </el-dialog>

    <el-dialog title="批量提醒" :visible.sync="batchReminderDialogVisible" width="520px" @closed="resetBatchReminderDialog">
      <el-form :model="batchReminderForm" label-width="96px">
        <el-form-item label="提醒数量">
          <span>{{ selectedSubscriptions.length }} 个租户</span>
        </el-form-item>
        <el-form-item label="提醒方式">
          <el-select v-model="batchReminderForm.remindChannel" placeholder="提醒方式" style="width: 100%">
            <el-option label="人工记录" value="manual" />
            <el-option label="电话" value="phone" />
            <el-option label="微信" value="wechat" />
            <el-option label="邮件" value="email" />
          </el-select>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model.trim="batchReminderForm.note" type="textarea" :rows="4" placeholder="记录本次批量提醒结果" />
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button @click="batchReminderDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="batchReminderSubmitting" @click="submitBatchReminder">保存</el-button>
      </span>
    </el-dialog>

    <el-dialog title="提醒历史" :visible.sync="reminderHistoryDialogVisible" width="760px" @closed="resetReminderHistoryDialog">
      <div class="history-target">
        {{ currentReminderHistoryTenant ? currentReminderHistoryTenant.tenantName : '-' }}
      </div>
      <el-table
        v-loading="reminderHistoryLoading"
        :data="reminderHistory"
        stripe
        empty-text="暂无提醒历史"
      >
        <el-table-column prop="createdAt" label="提醒时间" min-width="170">
          <template slot-scope="{ row }">{{ row.createdAt || '-' }}</template>
        </el-table-column>
        <el-table-column prop="channel" label="渠道" width="110">
          <template slot-scope="{ row }">{{ channelText(row.channel) }}</template>
        </el-table-column>
        <el-table-column prop="noteSummary" label="备注摘要" min-width="220">
          <template slot-scope="{ row }">{{ row.noteSummary || '-' }}</template>
        </el-table-column>
        <el-table-column prop="actor" label="操作者" min-width="130">
          <template slot-scope="{ row }">{{ row.actor || '-' }}</template>
        </el-table-column>
      </el-table>
      <span slot="footer">
        <el-button @click="reminderHistoryDialogVisible = false">关闭</el-button>
      </span>
    </el-dialog>
  </section>
</template>

<script>
import {
  exportPlatformSubscriptionExpiries,
  fetchPlatformSubscriptionExpiryReminderHistory,
  fetchPlatformSubscriptionExpiries,
  recordPlatformSubscriptionExpiryBatchReminder,
  recordPlatformSubscriptionExpiryReminder
} from '../api/platform'

function createDefaultFilters() {
  return {
    expiryStatus: '',
    planCode: '',
    keyword: ''
  }
}

function createDefaultReminderForm() {
  return {
    remindChannel: 'manual',
    note: ''
  }
}

export default {
  name: 'PlatformSubscriptionExpiries',
  data() {
    return {
      loading: false,
      exporting: false,
      reminderDialogVisible: false,
      batchReminderDialogVisible: false,
      reminderHistoryDialogVisible: false,
      reminderSubmitting: false,
      batchReminderSubmitting: false,
      reminderHistoryLoading: false,
      filters: createDefaultFilters(),
      subscriptions: [],
      selectedSubscriptions: [],
      currentReminderTenant: null,
      currentReminderHistoryTenant: null,
      reminderForm: createDefaultReminderForm(),
      batchReminderForm: createDefaultReminderForm(),
      reminderHistory: []
    }
  },
  async created() {
    await this.loadSubscriptions()
  },
  methods: {
    // 加载订阅到期运营队列，默认由后端只返回需要处理的续费风险记录。
    async loadSubscriptions() {
      this.loading = true
      try {
        const response = await fetchPlatformSubscriptionExpiries(this.buildFilters())
        this.subscriptions = response.data.data || []
      } finally {
        this.loading = false
      }
    },
    // 构建筛选参数，空值不传给后端，避免产生无意义查询条件。
    buildFilters() {
      return {
        expiryStatus: this.filters.expiryStatus || undefined,
        planCode: this.filters.planCode || undefined,
        keyword: this.filters.keyword || undefined
      }
    },
    async resetFilters() {
      this.filters = createDefaultFilters()
      await this.loadSubscriptions()
    },
    // 导出当前筛选结果，CSV 内容完全由后端生成并控制字段范围。
    async exportSubscriptions() {
      this.exporting = true
      try {
        const response = await exportPlatformSubscriptionExpiries(this.buildFilters())
        const exportResult = response.data.data
        this.downloadCsvFile(exportResult.filename, exportResult.content)
        this.$message.success(`已导出 ${exportResult.count} 条订阅到期记录`)
      } finally {
        this.exporting = false
      }
    },
    downloadCsvFile(filename, content) {
      const blob = new Blob([`\uFEFF${content}`], { type: 'text/csv;charset=utf-8;' })
      const url = window.URL.createObjectURL(blob)
      const link = document.createElement('a')
      link.href = url
      link.download = filename || 'platform-subscription-expiries.csv'
      link.click()
      window.URL.revokeObjectURL(url)
    },
    openReminderDialog(row) {
      this.currentReminderTenant = row
      this.reminderForm = createDefaultReminderForm()
      this.reminderDialogVisible = true
    },
    handleSelectionChange(selection) {
      this.selectedSubscriptions = selection
    },
    openBatchReminderDialog() {
      if (this.selectedSubscriptions.length === 0) {
        this.$message.warning('请选择需要提醒的租户')
        return
      }
      this.batchReminderForm = createDefaultReminderForm()
      this.batchReminderDialogVisible = true
    },
    async openReminderHistoryDialog(row) {
      this.currentReminderHistoryTenant = row
      this.reminderHistory = []
      this.reminderHistoryDialogVisible = true
      await this.loadReminderHistory()
    },
    // 加载单租户最近提醒历史，字段范围由平台后端统一脱敏控制。
    async loadReminderHistory() {
      if (!this.currentReminderHistoryTenant) {
        return
      }
      this.reminderHistoryLoading = true
      try {
        const response = await fetchPlatformSubscriptionExpiryReminderHistory(this.currentReminderHistoryTenant.tenantId)
        this.reminderHistory = response.data.data || []
      } finally {
        this.reminderHistoryLoading = false
      }
    },
    resetReminderDialog() {
      this.currentReminderTenant = null
      this.reminderForm = createDefaultReminderForm()
      this.reminderSubmitting = false
    },
    resetBatchReminderDialog() {
      this.batchReminderForm = createDefaultReminderForm()
      this.batchReminderSubmitting = false
    },
    resetReminderHistoryDialog() {
      this.currentReminderHistoryTenant = null
      this.reminderHistory = []
      this.reminderHistoryLoading = false
    },
    // 保存提醒记录只写平台审计，真实通知能力后续由独立任务接入。
    async submitReminder() {
      if (!this.currentReminderTenant) {
        return
      }
      if (!this.reminderForm.note) {
        this.$message.warning('请输入提醒备注')
        return
      }
      this.reminderSubmitting = true
      try {
        await recordPlatformSubscriptionExpiryReminder(this.currentReminderTenant.tenantId, this.reminderForm)
        this.$message.success('提醒记录已保存')
        this.reminderDialogVisible = false
        await this.loadSubscriptions()
      } finally {
        this.reminderSubmitting = false
      }
    },
    // 批量保存提醒记录时只提交租户编号、提醒渠道和备注，避免把列表中的非必要字段写入审计。
    async submitBatchReminder() {
      if (this.selectedSubscriptions.length === 0) {
        this.$message.warning('请选择需要提醒的租户')
        return
      }
      if (!this.batchReminderForm.note) {
        this.$message.warning('请输入提醒备注')
        return
      }
      const payload = {
        tenantIds: this.selectedSubscriptions.map(row => row.tenantId),
        remindChannel: this.batchReminderForm.remindChannel,
        note: this.batchReminderForm.note
      }
      this.batchReminderSubmitting = true
      try {
        const response = await recordPlatformSubscriptionExpiryBatchReminder(payload)
        const result = response.data.data || {}
        this.$message.success(`已批量保存 ${result.count || payload.tenantIds.length} 条提醒记录`)
        this.batchReminderDialogVisible = false
        await this.loadSubscriptions()
      } finally {
        this.batchReminderSubmitting = false
      }
    },
    expiryStatusText(status) {
      const labels = {
        active: '未到期',
        expiringSoon: '即将到期',
        expired: '已到期',
        unknown: '待核对'
      }
      return labels[status] || '待核对'
    },
    subscriptionExpiryTagType(status) {
      const types = {
        active: 'success',
        expiringSoon: 'warning',
        expired: 'danger',
        unknown: 'info'
      }
      return types[status] || 'info'
    },
    tenantStatusText(status) {
      return status === 'active' ? '启用中' : status === 'inactive' ? '已停用' : '待核对'
    },
    channelText(channel) {
      const labels = {
        manual: '人工记录',
        phone: '电话',
        wechat: '微信',
        email: '邮件'
      }
      return labels[channel] || '未知'
    }
  }
}
</script>

<style scoped>
.expiry-card {
  border: 1px solid #e5e7eb;
  border-radius: 8px;
}

.toolbar {
  display: flex;
  gap: 12px;
  margin-bottom: 16px;
  flex-wrap: wrap;
}

.filter-input {
  width: 160px;
}

.keyword-input {
  width: 220px;
}

.history-target {
  margin-bottom: 12px;
  font-weight: 600;
  color: #1f2937;
}
</style>
