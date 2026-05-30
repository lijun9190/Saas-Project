<template>
  <section v-loading="loading">
    <div class="page-head">
      <div>
        <p class="eyebrow">平台管理后台</p>
        <h1>客户成功</h1>
      </div>
      <div class="page-actions">
        <el-input-number
          v-model="filters.tenantId"
          class="tenant-filter"
          :min="1"
          controls-position="right"
          placeholder="租户编号"
        />
        <el-input
          v-model.trim="filters.featureCode"
          class="feature-filter"
          clearable
          placeholder="功能编码"
        />
        <el-date-picker
          v-model="filters.dateRange"
          class="date-filter"
          type="daterange"
          value-format="yyyy-MM-dd"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
        />
        <el-button type="primary" icon="el-icon-search" @click="loadUsageSummary">搜索</el-button>
        <el-button icon="el-icon-download" :loading="exporting" @click="exportUsageSummary">导出</el-button>
      </div>
    </div>

    <div class="metric-grid">
      <div class="metric"><span>使用次数</span><strong>{{ usageSummary.totalUsageCount || 0 }}</strong></div>
      <div class="metric"><span>统计分组</span><strong>{{ usageSummary.usageRows.length }}</strong></div>
      <div class="metric"><span>高优先级跟进</span><strong>{{ highPriorityCount }}</strong></div>
    </div>

    <div class="section-panel">
      <div class="section-head">
        <h2>功能使用统计</h2>
      </div>
      <el-table :data="usageSummary.usageRows" size="small" border empty-text="暂无使用统计">
        <el-table-column prop="tenantId" label="租户编号" min-width="120" />
        <el-table-column prop="featureCode" label="功能编码" min-width="180" />
        <el-table-column prop="usageCount" label="使用次数" min-width="120" />
      </el-table>
    </div>

    <div class="section-panel">
      <div class="section-head">
        <h2>客户成功跟进</h2>
      </div>
      <el-table :data="followUps" size="small" border empty-text="暂无跟进租户">
        <el-table-column prop="tenantId" label="租户编号" min-width="120" />
        <el-table-column prop="usageCount" label="使用次数" min-width="120" />
        <el-table-column prop="successStage" label="阶段" min-width="160" />
        <el-table-column label="跟进优先级" min-width="130">
          <template slot-scope="{ row }">
            <el-tag size="mini" :type="priorityTagType(row.followUpPriority)">
              {{ priorityLabel(row.followUpPriority) }}
            </el-tag>
          </template>
        </el-table-column>
      </el-table>
    </div>
  </section>
</template>

<script>
import {
  exportPlatformFeatureUsageSummary,
  fetchPlatformCustomerSuccessFollowUps,
  fetchPlatformFeatureUsageSummary
} from '../api/platform'

export default {
  name: 'PlatformTenantSuccess',
  data() {
    return {
      loading: false,
      exporting: false,
      filters: {
        tenantId: undefined,
        featureCode: '',
        dateRange: []
      },
      usageSummary: {
        totalUsageCount: 0,
        usageRows: []
      },
      followUps: []
    }
  },
  computed: {
    // 高优先级租户数量用于客户成功人员快速识别待跟进对象。
    highPriorityCount() {
      return this.followUps.filter(item => item.followUpPriority === 'high').length
    }
  },
  created() {
    this.loadPage()
  },
  methods: {
    // 初始化客户成功页，分别加载功能使用统计和跟进列表。
    async loadPage() {
      this.loading = true
      try {
        await Promise.all([this.loadUsageSummary(), this.loadFollowUps()])
      } finally {
        this.loading = false
      }
    },
    // 根据当前筛选条件查询功能使用聚合统计。
    async loadUsageSummary() {
      const response = await fetchPlatformFeatureUsageSummary(this.queryParams())
      const data = response.data.data || {}
      this.usageSummary = {
        totalUsageCount: data.totalUsageCount || 0,
        usageRows: data.usageRows || []
      }
    },
    // 查询客户成功跟进列表，后端不会返回企业联系人等敏感字段。
    async loadFollowUps() {
      const response = await fetchPlatformCustomerSuccessFollowUps()
      this.followUps = response.data.data || []
    },
    // 导出当前筛选条件下的功能使用统计。
    async exportUsageSummary() {
      this.exporting = true
      try {
        const response = await exportPlatformFeatureUsageSummary(this.queryParams())
        const data = response.data.data || {}
        this.$message.success(`已生成 ${data.filename || 'platform-feature-usage.csv'}，共 ${data.count || 0} 行`)
      } finally {
        this.exporting = false
      }
    },
    // 组装查询参数，空值不传给后端。
    queryParams() {
      const range = this.filters.dateRange || []
      return {
        tenantId: this.filters.tenantId || undefined,
        featureCode: this.filters.featureCode || undefined,
        startDate: range[0] || undefined,
        endDate: range[1] || undefined
      }
    },
    priorityTagType(priority) {
      if (priority === 'high') {
        return 'danger'
      }
      if (priority === 'medium') {
        return 'warning'
      }
      return 'success'
    },
    priorityLabel(priority) {
      return {
        high: '高',
        medium: '中',
        low: '低'
      }[priority] || priority || '-'
    }
  }
}
</script>

<style scoped>
.tenant-filter {
  width: 140px;
}

.feature-filter {
  width: 180px;
}

.date-filter {
  width: 260px;
}
</style>
