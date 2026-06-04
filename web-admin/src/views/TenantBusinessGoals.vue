<template>
  <section class="tenant-business-goals">
    <div class="page-header goals-header">
      <div>
        <h1>经营目标</h1>
        <p>按月度或季度跟踪新签、续约、回款、拜访、工单和跟进完成率</p>
      </div>
      <div class="header-actions">
        <el-button icon="el-icon-refresh" :loading="loading" @click="reloadAll">刷新</el-button>
      </div>
    </div>

    <section class="goal-filter">
      <el-form inline size="small">
        <el-form-item label="周期">
          <el-select v-model="filters.periodType" @change="reloadAll">
            <el-option label="月度" value="month" />
            <el-option label="季度" value="quarter" />
          </el-select>
        </el-form-item>
        <el-form-item label="周期键">
          <el-input v-model.trim="filters.periodKey" placeholder="2026-06 / 2026-Q2" />
        </el-form-item>
        <el-form-item label="指标">
          <el-select v-model="filters.metricCode" clearable placeholder="全部">
            <el-option v-for="item in metricOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="维度">
          <el-select v-model="filters.dimensionType" clearable placeholder="全部">
            <el-option label="租户" value="tenant" />
            <el-option label="部门" value="department" />
            <el-option label="负责人" value="owner" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" icon="el-icon-search" @click="reloadAll">筛选</el-button>
        </el-form-item>
      </el-form>
    </section>

    <el-alert
      v-if="errorMessage"
      class="goal-state"
      :title="errorMessage"
      type="error"
      show-icon
      :closable="false"
    />

    <div class="goals-layout">
      <section class="goal-form-panel">
        <div class="panel-head">
          <h2>{{ editingGoalId ? '编辑目标' : '创建目标' }}</h2>
          <el-button v-if="editingGoalId" type="text" size="mini" @click="resetGoalForm">取消编辑</el-button>
        </div>
        <el-form label-position="top" size="small">
          <el-form-item label="指标">
            <el-select v-model="goalForm.metricCode">
              <el-option v-for="item in metricOptions" :key="item.value" :label="item.label" :value="item.value" />
            </el-select>
          </el-form-item>
          <el-form-item label="周期">
            <el-select v-model="goalForm.periodType">
              <el-option label="月度" value="month" />
              <el-option label="季度" value="quarter" />
            </el-select>
          </el-form-item>
          <el-form-item label="周期键">
            <el-input v-model.trim="goalForm.periodKey" placeholder="2026-06 / 2026-Q2" />
          </el-form-item>
          <el-form-item label="维度">
            <el-select v-model="goalForm.dimensionType">
              <el-option label="租户" value="tenant" />
              <el-option label="部门" value="department" />
              <el-option label="负责人" value="owner" />
            </el-select>
          </el-form-item>
          <el-form-item v-if="goalForm.dimensionType === 'department'" label="部门ID">
            <el-input v-model.trim="goalForm.departmentId" placeholder="部门ID" />
          </el-form-item>
          <el-form-item v-if="goalForm.dimensionType === 'owner'" label="负责人ID">
            <el-input v-model.trim="goalForm.ownerUserId" placeholder="用户ID" />
          </el-form-item>
          <el-form-item label="目标值">
            <el-input v-model.trim="goalForm.targetValue" placeholder="金额填分，数量填个，比例填百分比" />
          </el-form-item>
          <el-button type="primary" icon="el-icon-check" :loading="saving" @click="submitBusinessGoal">
            {{ editingGoalId ? '保存修改' : '创建目标' }}
          </el-button>
        </el-form>
      </section>

      <section class="goal-table-panel">
        <div class="panel-head">
          <h2>目标列表</h2>
          <span>{{ goalRows.length }} 项</span>
        </div>
        <el-table v-loading="loading" :data="goalRows" size="small" border empty-text="暂无经营目标">
          <el-table-column prop="metricCode" label="指标" min-width="140">
            <template slot-scope="{ row }">{{ metricLabel(row.metricCode) }}</template>
          </el-table-column>
          <el-table-column prop="periodKey" label="周期" width="120" />
          <el-table-column prop="dimensionType" label="维度" width="110">
            <template slot-scope="{ row }">{{ dimensionLabel(row.dimensionType) }}</template>
          </el-table-column>
          <el-table-column prop="targetValue" label="目标值" width="120">
            <template slot-scope="{ row }">{{ goalValueText(row) }}</template>
          </el-table-column>
          <el-table-column prop="status" label="状态" width="90">
            <template slot-scope="{ row }">{{ row.status === 'active' ? '有效' : '停用' }}</template>
          </el-table-column>
          <el-table-column label="操作" width="128" fixed="right">
            <template slot-scope="{ row }">
              <el-button type="text" size="mini" @click="editBusinessGoal(row)">编辑</el-button>
              <el-button type="text" size="mini" @click="disableBusinessGoal(row)">停用</el-button>
            </template>
          </el-table-column>
        </el-table>
      </section>
    </div>

    <section class="goal-progress-panel">
      <div class="panel-head">
        <h2>达成率与排名</h2>
        <span>按完成值降序</span>
      </div>
      <el-table v-loading="progressLoading" :data="progressRows" size="small" border empty-text="暂无目标进度">
        <el-table-column prop="rank" label="排名" width="80" />
        <el-table-column prop="metricCode" label="指标" min-width="150">
          <template slot-scope="{ row }">{{ metricLabel(row.metricCode) }}</template>
        </el-table-column>
        <el-table-column prop="targetValue" label="目标" width="130">
          <template slot-scope="{ row }">{{ goalValueText(row) }}</template>
        </el-table-column>
        <el-table-column prop="actualValue" label="完成" width="130">
          <template slot-scope="{ row }">{{ progressValueText(row) }}</template>
        </el-table-column>
        <el-table-column prop="completionRate" label="达成率" width="110">
          <template slot-scope="{ row }">{{ row.amountMasked ? '需金额权限' : `${row.completionRate || 0}%` }}</template>
        </el-table-column>
        <el-table-column prop="gapValue" label="差距" width="130">
          <template slot-scope="{ row }">{{ gapValueText(row) }}</template>
        </el-table-column>
      </el-table>
    </section>
  </section>
</template>

<script>
import {
  createTenantBusinessGoal,
  disableTenantBusinessGoal,
  fetchTenantBusinessGoalProgress,
  fetchTenantBusinessGoals,
  updateTenantBusinessGoal
} from '../api/tenant'

export default {
  name: 'TenantBusinessGoals',
  data() {
    return {
      loading: false,
      progressLoading: false,
      saving: false,
      errorMessage: '',
      editingGoalId: null,
      goalRows: [],
      progressRows: [],
      filters: {
        periodType: 'month',
        periodKey: '2026-06',
        metricCode: '',
        dimensionType: ''
      },
      goalForm: {
        metricCode: 'new_contract_amount',
        periodType: 'month',
        periodKey: '2026-06',
        dimensionType: 'tenant',
        departmentId: '',
        ownerUserId: '',
        targetValue: ''
      },
      metricOptions: [
        { value: 'new_contract_amount', label: '新签金额' },
        { value: 'renewal_amount', label: '续约金额' },
        { value: 'payment_amount', label: '回款金额' },
        { value: 'visit_count', label: '拜访数' },
        { value: 'ticket_response', label: '工单响应' },
        { value: 'follow_completion_rate', label: '跟进完成率' }
      ]
    }
  },
  created() {
    this.reloadAll()
  },
  methods: {
    // 同步加载目标配置和达成率，两个接口都由后端按当前租户收敛。
    reloadAll() {
      this.loadBusinessGoals()
      this.loadGoalProgress()
    },
    // 加载目标列表，前端筛选只传周期、指标和维度，不传租户编号。
    async loadBusinessGoals() {
      this.loading = true
      this.errorMessage = ''
      try {
        const response = await fetchTenantBusinessGoals({ ...this.filters })
        this.goalRows = response.data.data || []
      } catch (error) {
        this.goalRows = []
        this.errorMessage = '经营目标加载失败'
      } finally {
        this.loading = false
      }
    },
    // 加载目标进度，金额类字段以服务端脱敏结果为准。
    async loadGoalProgress() {
      this.progressLoading = true
      try {
        const response = await fetchTenantBusinessGoalProgress({ ...this.filters })
        this.progressRows = response.data.data || []
      } catch (error) {
        this.progressRows = []
      } finally {
        this.progressLoading = false
      }
    },
    // 创建或编辑经营目标，维度字段按选择项提交，租户和创建人由后端确定。
    async submitBusinessGoal() {
      this.saving = true
      try {
        const payload = this.goalPayload()
        if (this.editingGoalId) {
          await updateTenantBusinessGoal(this.editingGoalId, payload)
        } else {
          await createTenantBusinessGoal(payload)
        }
        this.resetGoalForm()
        this.reloadAll()
      } catch (error) {
        this.errorMessage = '经营目标保存失败'
      } finally {
        this.saving = false
      }
    },
    editBusinessGoal(row) {
      this.editingGoalId = row.id
      this.goalForm = {
        metricCode: row.metricCode,
        periodType: row.periodType,
        periodKey: row.periodKey,
        dimensionType: row.dimensionType,
        departmentId: row.departmentId || '',
        ownerUserId: row.ownerUserId || '',
        targetValue: String(row.targetValue || '')
      }
    },
    // 停用目标只调用状态接口，不从前端删除历史目标。
    async disableBusinessGoal(row) {
      await disableTenantBusinessGoal(row.id)
      this.reloadAll()
    },
    resetGoalForm() {
      this.editingGoalId = null
      this.goalForm = {
        metricCode: 'new_contract_amount',
        periodType: this.filters.periodType,
        periodKey: this.filters.periodKey,
        dimensionType: 'tenant',
        departmentId: '',
        ownerUserId: '',
        targetValue: ''
      }
    },
    goalPayload() {
      return {
        metricCode: this.goalForm.metricCode,
        periodType: this.goalForm.periodType,
        periodKey: this.goalForm.periodKey,
        dimensionType: this.goalForm.dimensionType,
        departmentId: this.goalForm.dimensionType === 'department' ? this.goalForm.departmentId : null,
        ownerUserId: this.goalForm.dimensionType === 'owner' ? this.goalForm.ownerUserId : null,
        targetValue: Number(this.goalForm.targetValue || 0)
      }
    },
    metricLabel(value) {
      const current = this.metricOptions.find(item => item.value === value)
      return current ? current.label : value
    },
    dimensionLabel(value) {
      return { tenant: '租户', department: '部门', owner: '负责人' }[value] || value
    },
    goalValueText(row) {
      if (this.isAmountMetric(row.metricCode)) {
        return this.formatMoney(row.targetValue)
      }
      return row.targetValue === undefined || row.targetValue === null ? '-' : row.targetValue
    },
    progressValueText(row) {
      if (row.amountMasked) {
        return row.actualValueText || '需金额权限'
      }
      if (this.isAmountMetric(row.metricCode)) {
        return this.formatMoney(row.actualValue)
      }
      return row.actualValue === undefined || row.actualValue === null ? '-' : row.actualValue
    },
    gapValueText(row) {
      if (row.amountMasked) {
        return '需金额权限'
      }
      if (this.isAmountMetric(row.metricCode)) {
        return this.formatMoney(row.gapValue)
      }
      return row.gapValue === undefined || row.gapValue === null ? '-' : row.gapValue
    },
    isAmountMetric(metricCode) {
      return ['new_contract_amount', 'renewal_amount', 'payment_amount'].indexOf(metricCode) >= 0
    },
    formatMoney(value) {
      if (value === undefined || value === null) {
        return '-'
      }
      return `${(Number(value) / 100).toLocaleString('zh-CN', { maximumFractionDigits: 0 })} 元`
    }
  }
}
</script>

<style scoped>
.tenant-business-goals {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.goals-header {
  align-items: flex-start;
}

.header-actions {
  display: flex;
  gap: 8px;
}

.goal-filter,
.goal-form-panel,
.goal-table-panel,
.goal-progress-panel {
  padding: 16px;
  background: #ffffff;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
}

.goals-layout {
  display: grid;
  grid-template-columns: 300px minmax(0, 1fr);
  gap: 16px;
}

.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.panel-head h2 {
  margin: 0;
  color: #111827;
  font-size: 18px;
}

.panel-head span {
  color: #64748b;
  font-size: 12px;
}

.goal-state {
  margin: 0;
}

.goal-form-panel :deep(.el-select) {
  width: 100%;
}

@media (max-width: 900px) {
  .goals-layout {
    grid-template-columns: 1fr;
  }

  .goal-filter :deep(.el-form-item) {
    display: block;
    margin-right: 0;
  }

  .header-actions {
    flex-direction: column;
  }
}
</style>
