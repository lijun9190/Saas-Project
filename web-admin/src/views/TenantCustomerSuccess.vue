<template>
  <section class="customer-success-page">
    <div class="page-header">
      <div>
        <h1>客户成功看板</h1>
        <p>续约风险、逾期工单、低满意度和待回访客户</p>
      </div>
      <el-button icon="el-icon-refresh" :loading="loading" @click="loadDashboard">刷新</el-button>
    </div>

    <el-form class="filter-bar" inline size="small">
      <el-form-item label="负责人">
        <el-input v-model.trim="filters.ownerUserId" placeholder="用户ID" />
      </el-form-item>
      <el-form-item label="生命周期">
        <el-select v-model="filters.lifecycleStage" clearable placeholder="全部">
          <el-option label="活跃客户" value="active" />
          <el-option label="流失风险" value="risk" />
          <el-option label="沉默客户" value="dormant" />
        </el-select>
      </el-form-item>
      <el-form-item label="健康状态">
        <el-select v-model="filters.healthStatus" clearable placeholder="全部">
          <el-option label="健康" value="healthy" />
          <el-option label="风险" value="risk" />
          <el-option label="流失" value="lost" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="el-icon-search" @click="loadDashboard">筛选</el-button>
      </el-form-item>
    </el-form>

    <div class="metric-grid">
      <div>
        <span>续约风险客户</span>
        <strong>{{ renewalRiskCustomers.length }}</strong>
      </div>
      <div>
        <span>逾期工单</span>
        <strong>{{ overdueTickets.length }}</strong>
      </div>
      <div>
        <span>低满意度客户</span>
        <strong>{{ lowSatisfactionCustomers.length }}</strong>
      </div>
      <div>
        <span>待回访客户</span>
        <strong>{{ pendingVisitCustomers.length }}</strong>
      </div>
    </div>

    <el-row :gutter="16">
      <el-col :xs="24" :lg="12">
        <section class="data-panel">
          <h2>续约风险客户</h2>
          <el-table :data="renewalRiskCustomers" size="small" border>
            <el-table-column prop="customerName" label="客户" min-width="160" />
            <el-table-column prop="ownerUserId" label="负责人" width="90" />
            <el-table-column prop="healthStatus" label="健康状态" width="100" />
          </el-table>
        </section>
      </el-col>
      <el-col :xs="24" :lg="12">
        <section class="data-panel">
          <h2>低满意度客户</h2>
          <el-table :data="lowSatisfactionCustomers" size="small" border>
            <el-table-column prop="customerName" label="客户" min-width="160" />
            <el-table-column prop="latestSatisfactionScore" label="满意度" width="90" />
            <el-table-column prop="ownerUserId" label="负责人" width="90" />
          </el-table>
        </section>
      </el-col>
    </el-row>
  </section>
</template>

<script>
import { fetchTenantCustomerSuccessDashboard } from '../api/tenant'

export default {
  name: 'TenantCustomerSuccess',
  data() {
    return {
      loading: false,
      filters: {
        ownerUserId: '',
        departmentId: '',
        lifecycleStage: '',
        healthStatus: ''
      },
      dashboard: {}
    }
  },
  computed: {
    renewalRiskCustomers() {
      return this.dashboard.renewalRiskCustomers || []
    },
    overdueTickets() {
      return this.dashboard.overdueTickets || []
    },
    lowSatisfactionCustomers() {
      return this.dashboard.lowSatisfactionCustomers || []
    },
    pendingVisitCustomers() {
      return this.dashboard.pendingVisitCustomers || []
    }
  },
  created() {
    this.loadDashboard()
  },
  methods: {
    // 加载客户成功看板，所有筛选都由后端按当前登录态收敛。
    async loadDashboard() {
      this.loading = true
      try {
        const params = Object.assign({}, this.filters)
        if (!params.ownerUserId) {
          delete params.ownerUserId
        }
        const response = await fetchTenantCustomerSuccessDashboard(params)
        this.dashboard = response.data.data || {}
      } catch (error) {
        this.dashboard = {}
        this.$message.error('客户成功看板加载失败')
      } finally {
        this.loading = false
      }
    }
  }
}
</script>

<style scoped>
.customer-success-page {
  padding: 24px;
}

.page-header,
.filter-bar,
.metric-grid,
.data-panel {
  margin-bottom: 16px;
}

.page-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
}

.page-header h1,
.data-panel h2 {
  margin: 0 0 8px;
}

.page-header p {
  margin: 0;
  color: #64748b;
}

.metric-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(160px, 1fr));
  gap: 12px;
}

.metric-grid > div {
  border: 1px solid #dcdfe6;
  border-radius: 6px;
  padding: 14px;
  background: #fff;
}

.metric-grid span {
  display: block;
  color: #64748b;
  margin-bottom: 8px;
}

.metric-grid strong {
  font-size: 24px;
}
</style>
