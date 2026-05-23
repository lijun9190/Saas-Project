<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">CRM 客户运营</p>
        <h1>重点客户</h1>
      </div>
      <div class="page-actions">
        <el-button icon="el-icon-back" @click="openSalesWorkbench">返回工作台</el-button>
        <el-button icon="el-icon-refresh" :loading="loading" @click="loadPriorityCustomerPage">刷新</el-button>
        <el-button
          type="primary"
          icon="el-icon-plus"
          :loading="priorityCustomerTaskCreating"
          @click="createPriorityCustomerTasks"
        >生成重点客户跟进</el-button>
      </div>
    </div>

    <div v-loading="loading" class="priority-body">
      <el-card shadow="never" class="priority-card wide-card">
        <div slot="header" class="card-head">
          <strong>重点客户视图</strong>
          <span>集中查看高优先级和重点客户的跟进状态与商机机会。</span>
        </div>
        <el-table :data="priorityCustomers" size="small" empty-text="暂无重点客户">
          <el-table-column prop="name" label="客户" min-width="130" />
          <el-table-column prop="priorityName" label="优先级" width="100" />
          <el-table-column prop="owner" label="负责人" width="100" />
          <el-table-column label="客户评分" width="120">
            <template slot-scope="{ row }">
              <el-tag size="mini" :type="customerScoreTagType(row.customerScore)">
                {{ row.customerScore || 0 }} · {{ row.customerScoreLevel || '普通维护' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="activityStatusName" label="活跃度" width="110" />
          <el-table-column prop="unfollowedDays" label="未跟进天数" width="110" />
          <el-table-column label="推进中商机" width="110">
            <template slot-scope="{ row }">{{ row.openOpportunityCount || 0 }} 个</template>
          </el-table-column>
          <el-table-column label="商机金额" width="120">
            <template slot-scope="{ row }">{{ formatMoney(row.openOpportunityAmountCent) }}</template>
          </el-table-column>
          <el-table-column prop="nearestExpectedCloseDate" label="最近预计成交" width="120" />
          <el-table-column label="操作" width="90">
            <template slot-scope="{ row }">
              <el-button type="text" size="mini" @click="openCustomer(row)">详情</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-card>

      <el-card shadow="never" class="priority-card wide-card">
        <div slot="header" class="card-head">
          <strong>自动化执行记录</strong>
          <span>查看系统生成客户跟进任务的创建和跳过情况。</span>
        </div>
        <el-table :data="automationExecutionLogs" size="small" empty-text="暂无自动化执行记录">
          <el-table-column prop="ruleName" label="规则" min-width="160" />
          <el-table-column prop="status" label="状态" width="90" />
          <el-table-column prop="createdCount" label="创建" width="80" />
          <el-table-column prop="skippedCount" label="跳过" width="80" />
          <el-table-column prop="detail" label="说明" min-width="160" />
          <el-table-column prop="executedAt" label="执行时间" min-width="150" />
        </el-table>
      </el-card>
    </div>
  </section>
</template>

<script>
import {
  createPriorityCustomerFollowTasks,
  fetchTenantAutomationExecutionLogs,
  fetchTenantPriorityCustomers
} from '../api/tenant'
import { buildPlanLimitMessageFromError } from '../utils/planLimitMessages'

export default {
  name: 'TenantPriorityCustomers',
  data() {
    return {
      loading: false,
      priorityCustomerTaskCreating: false,
      priorityCustomers: [],
      automationExecutionLogs: []
    }
  },
  created() {
    this.loadPriorityCustomerPage()
  },
  methods: {
    // 加载重点客户页的客户列表和自动化记录，租户与负责人范围都由后端登录态收敛。
    async loadPriorityCustomerPage() {
      this.loading = true
      try {
        await Promise.all([
          this.loadPriorityCustomers(),
          this.loadAutomationExecutionLogs()
        ])
      } finally {
        this.loading = false
      }
    },
    // 加载当前用户可见的重点客户，后端负责租户隔离和负责人数据权限。
    async loadPriorityCustomers() {
      try {
        const response = await fetchTenantPriorityCustomers()
        this.priorityCustomers = response.data.data || []
      } catch (error) {
        this.priorityCustomers = []
        this.showPlanLimitError(error, '重点客户加载失败')
      }
    },
    // 加载自动化执行记录，帮助销售确认重点客户任务生成结果。
    async loadAutomationExecutionLogs() {
      try {
        const response = await fetchTenantAutomationExecutionLogs()
        this.automationExecutionLogs = response.data.data || []
      } catch (error) {
        this.automationExecutionLogs = []
      }
    },
    // 为当前可见重点客户生成待办，前端不传客户编号以避免绕过服务端范围。
    async createPriorityCustomerTasks() {
      this.priorityCustomerTaskCreating = true
      try {
        const response = await createPriorityCustomerFollowTasks()
        const result = response.data.data || {}
        this.$message.success(`已生成 ${result.createdCount || 0} 条重点客户跟进任务`)
        await this.loadPriorityCustomerPage()
      } catch (error) {
        this.showPlanLimitError(error, '重点客户任务生成失败')
      } finally {
        this.priorityCustomerTaskCreating = false
      }
    },
    // 从重点客户行进入客户管理页，继续补联系人、备注或查看时间线。
    openCustomer(row) {
      this.$router.push({
        path: '/tenant/crm/customers',
        query: {
          customerId: row.id
        }
      })
    },
    // 返回销售工作台，便于销售在客户页和今日行动入口之间切换。
    openSalesWorkbench() {
      this.$router.push({
        path: '/tenant/crm/sales-workbench'
      })
    },
    formatMoney(amountCent) {
      const amount = Number(amountCent || 0) / 100
      return `${amount.toLocaleString('zh-CN', { minimumFractionDigits: 0, maximumFractionDigits: 0 })} 元`
    },
    customerScoreTagType(score) {
      const value = Number(score || 0)
      if (value >= 85) {
        return 'danger'
      }
      if (value >= 60) {
        return 'warning'
      }
      if (value >= 30) {
        return 'success'
      }
      return 'info'
    },
    // 展示套餐限制或普通业务错误，保持与销售工作台一致的提示口径。
    showPlanLimitError(error, fallback) {
      this.$message.error(buildPlanLimitMessageFromError(error, fallback))
    }
  }
}
</script>

<style scoped>
.priority-body {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.priority-card {
  border: 1px solid #e5e7eb;
}

.wide-card {
  grid-column: 1 / -1;
}

.card-head {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.card-head span {
  color: #64748b;
  font-size: 13px;
}
</style>
