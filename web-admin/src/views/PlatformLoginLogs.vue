<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">平台管理后台</p>
        <h1>登录日志</h1>
      </div>
    </div>

    <el-card shadow="never" class="login-log-card">
      <div class="toolbar">
        <el-select v-model="filters.loginResult" clearable placeholder="登录结果" size="small" @change="loadLogs">
          <el-option label="成功" value="success" />
          <el-option label="失败" value="failed" />
        </el-select>
        <el-select v-model="filters.userType" clearable placeholder="用户类型" size="small" @change="loadLogs">
          <el-option label="租户用户" value="tenant" />
          <el-option label="平台账号" value="platform" />
          <el-option label="未知账号" value="unknown" />
        </el-select>
        <el-date-picker
          v-model="loginTimeRange"
          type="datetimerange"
          size="small"
          start-placeholder="开始时间"
          end-placeholder="结束时间"
          value-format="yyyy-MM-dd HH:mm:ss"
          range-separator="至"
          @change="loadLogs"
        />
        <el-button size="small" @click="resetFilters">重置</el-button>
        <el-button size="small" :loading="exporting" @click="exportLogs">导出</el-button>
      </div>

      <el-table v-loading="loading" :data="logs" stripe>
        <el-table-column prop="createdAt" label="时间" min-width="160">
          <template slot-scope="{ row }">{{ row.createdAt || '-' }}</template>
        </el-table-column>
        <el-table-column prop="tenantName" label="企业" min-width="120" />
        <el-table-column prop="actor" label="用户" min-width="120">
          <template slot-scope="{ row }">{{ row.actor || '-' }}</template>
        </el-table-column>
        <el-table-column prop="loginAccount" label="登录账号" min-width="150" />
        <el-table-column prop="userType" label="用户类型" width="110">
          <template slot-scope="{ row }">{{ userTypeLabel(row.userType) }}</template>
        </el-table-column>
        <el-table-column prop="loginResult" label="结果" width="100">
          <template slot-scope="{ row }">
            <el-tag size="mini" :type="row.loginResult === 'success' ? 'success' : 'danger'">
              {{ resultLabel(row.loginResult) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="riskLabel" label="风险" width="110">
          <template slot-scope="{ row }">
            <el-tag size="mini" :type="riskTagType(row.riskLevel)" :title="row.riskReason || ''">
              {{ row.riskLabel || '正常' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="ipFailureCount" label="失败次数" width="100">
          <template slot-scope="{ row }">{{ row.ipFailureCount || 0 }}</template>
        </el-table-column>
        <el-table-column prop="failureReason" label="失败原因" min-width="140">
          <template slot-scope="{ row }">{{ row.failureReason || '-' }}</template>
        </el-table-column>
        <el-table-column prop="ipAddress" label="IP" min-width="120">
          <template slot-scope="{ row }">{{ row.ipAddress || '-' }}</template>
        </el-table-column>
        <el-table-column prop="userAgent" label="UA" min-width="220" show-overflow-tooltip>
          <template slot-scope="{ row }">{{ row.userAgent || '-' }}</template>
        </el-table-column>
      </el-table>
    </el-card>
  </section>
</template>

<script>
import { exportPlatformLoginLogs, fetchPlatformLoginLogs } from '../api/platform'

export default {
  name: 'PlatformLoginLogs',
  data() {
    return {
      loading: false,
      exporting: false,
      logs: [],
      filters: {
        loginResult: '',
        userType: '',
        startTime: '',
        endTime: ''
      },
      loginTimeRange: []
    }
  },
  async created() {
    await this.loadLogs()
  },
  methods: {
    // 加载结构化登录日志，平台运营可按结果、账号类型和时间范围快速筛查异常登录。
    async loadLogs() {
      this.loading = true
      try {
        this.syncTimeRange()
        const response = await fetchPlatformLoginLogs(this.filters)
        this.logs = response.data.data
      } finally {
        this.loading = false
      }
    },
    // 清空筛选条件后重新加载最近登录记录。
    async resetFilters() {
      this.filters = {
        loginResult: '',
        userType: '',
        startTime: '',
        endTime: ''
      }
      this.loginTimeRange = []
      await this.loadLogs()
    },
    // 将 Element UI 日期范围拆成后端可下推的起止时间参数。
    syncTimeRange() {
      const range = Array.isArray(this.loginTimeRange) ? this.loginTimeRange : []
      this.filters.startTime = range[0] || ''
      this.filters.endTime = range[1] || ''
    },
    // 导出当前筛选条件下的登录日志，后端只返回脱敏后的安全审计字段。
    async exportLogs() {
      this.exporting = true
      try {
        this.syncTimeRange()
        const response = await exportPlatformLoginLogs(this.filters)
        const data = response.data.data
        const blob = new Blob([`\uFEFF${data.content}`], { type: 'text/csv;charset=utf-8;' })
        const url = window.URL.createObjectURL(blob)
        const link = document.createElement('a')
        link.href = url
        link.download = data.filename
        link.click()
        window.URL.revokeObjectURL(url)
        this.$message.success(`已导出 ${data.count} 条登录日志`)
      } finally {
        this.exporting = false
      }
    },
    resultLabel(result) {
      return result === 'success' ? '成功' : '失败'
    },
    userTypeLabel(userType) {
      const labels = {
        tenant: '租户用户',
        platform: '平台账号',
        unknown: '未知账号'
      }
      return labels[userType] || userType || '-'
    },
    riskTagType(riskLevel) {
      const types = {
        high: 'danger',
        medium: 'warning',
        low: 'success'
      }
      return types[riskLevel] || 'info'
    }
  }
}
</script>

<style scoped>
.login-log-card {
  border: 1px solid #e5e7eb;
  border-radius: 8px;
}

.toolbar {
  display: flex;
  gap: 12px;
  margin-bottom: 16px;
  flex-wrap: wrap;
}

.toolbar .el-date-editor {
  width: 360px;
  max-width: 100%;
}
</style>
