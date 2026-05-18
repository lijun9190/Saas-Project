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
        <el-button size="small" @click="resetFilters">重置</el-button>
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
import { fetchPlatformLoginLogs } from '../api/platform'

export default {
  name: 'PlatformLoginLogs',
  data() {
    return {
      loading: false,
      logs: [],
      filters: {
        loginResult: '',
        userType: ''
      }
    }
  },
  async created() {
    await this.loadLogs()
  },
  methods: {
    // 加载结构化登录日志，平台运营可按结果和账号类型快速筛查异常登录。
    async loadLogs() {
      this.loading = true
      try {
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
        userType: ''
      }
      await this.loadLogs()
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
</style>
