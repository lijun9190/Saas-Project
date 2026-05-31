<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">平台管理后台</p>
        <h1>审计日志</h1>
      </div>
    </div>
    <el-form :inline="true" :model="filters" size="small" class="audit-filters">
      <el-form-item label="动作">
        <el-input v-model.trim="filters.action" placeholder="customer.merged" clearable />
      </el-form-item>
      <el-form-item label="对象类型">
        <el-input v-model.trim="filters.objectType" placeholder="customer" clearable />
      </el-form-item>
      <el-form-item label="对象ID">
        <el-input-number v-model="filters.objectId" :min="1" controls-position="right" />
      </el-form-item>
      <el-form-item label="操作者">
        <el-input-number v-model="filters.actorUserId" :min="1" controls-position="right" />
      </el-form-item>
      <el-form-item label="日期">
        <el-date-picker
          v-model="filters.createdRange"
          type="daterange"
          value-format="yyyy-MM-dd"
          range-separator="至"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
        />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="loadLogs">筛选</el-button>
        <el-button @click="resetFilters">重置</el-button>
      </el-form-item>
    </el-form>
    <el-table :data="logs" stripe>
      <el-table-column prop="tenantName" label="企业" />
      <el-table-column prop="actor" label="操作者" />
      <el-table-column prop="action" label="动作" />
      <el-table-column prop="objectType" label="对象类型" />
      <el-table-column prop="objectId" label="对象ID" />
      <el-table-column prop="riskLevel" label="风险等级" />
      <el-table-column prop="detail" label="详情" />
    </el-table>
  </section>
</template>

<script>
import { fetchPlatformAuditLogs } from '../api/platform'

export default {
  name: 'PlatformAuditLogs',
  data() {
    return {
      logs: [],
      filters: {
        action: '',
        objectType: '',
        objectId: null,
        actorUserId: null,
        createdRange: []
      }
    }
  },
  async created() {
    await this.loadLogs()
  },
  methods: {
    // 加载平台审计日志，支撑跨租户运营动作追踪。
    async loadLogs() {
      const response = await fetchPlatformAuditLogs(this.buildParams())
      this.logs = response.data.data
    },
    // 组装审计筛选参数，平台页只传固定白名单字段。
    buildParams() {
      const params = {}
      if (this.filters.action) {
        params.action = this.filters.action
      }
      if (this.filters.objectType) {
        params.objectType = this.filters.objectType
      }
      if (this.filters.objectId) {
        params.objectId = this.filters.objectId
      }
      if (this.filters.actorUserId) {
        params.actorUserId = this.filters.actorUserId
      }
      if (this.filters.createdRange && this.filters.createdRange.length === 2) {
        params.startDate = this.filters.createdRange[0]
        params.endDate = this.filters.createdRange[1]
      }
      return params
    },
    async resetFilters() {
      this.filters = {
        action: '',
        objectType: '',
        objectId: null,
        actorUserId: null,
        createdRange: []
      }
      await this.loadLogs()
    }
  }
}
</script>

<style scoped>
.audit-filters {
  margin-bottom: 12px;
}
</style>
