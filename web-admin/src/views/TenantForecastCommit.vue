<template>
  <section class="tenant-forecast-commit">
    <div class="page-header forecast-header">
      <div>
        <h1>预测提交</h1>
        <p>按周期提交 forecast commit，固化当前可见范围内的开放商机快照</p>
      </div>
      <div class="header-actions">
        <el-button icon="el-icon-refresh" :loading="loadingPipelines" @click="loadSalesProcess">刷新管道</el-button>
      </div>
    </div>

    <el-alert
      v-if="errorMessage"
      class="forecast-state"
      :title="errorMessage"
      type="error"
      show-icon
      :closable="false"
    />

    <div class="forecast-layout">
      <section class="forecast-form-panel">
        <div class="panel-head">
          <h2>提交预测</h2>
          <span>{{ scopeLabel(commitForm.scopeType) }}</span>
        </div>
        <el-form label-position="top" size="small">
          <div class="form-grid">
            <el-form-item label="周期">
              <el-select v-model="commitForm.periodType" class="full-field" @change="onPeriodTypeChange">
                <el-option v-for="item in periodOptions" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
            <el-form-item label="周期键">
              <el-input v-model.trim="commitForm.periodKey" placeholder="2026-06 / 2026-Q2 / 2026" />
            </el-form-item>
            <el-form-item label="范围">
              <el-select v-model="commitForm.scopeType" class="full-field" @change="onScopeChange">
                <el-option v-for="item in availableScopeOptions" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
            <el-form-item label="销售管道">
              <el-select v-model="commitForm.pipelineCode" class="full-field">
                <el-option v-for="pipeline in pipelines" :key="pipeline.pipelineCode" :label="pipeline.pipelineName" :value="pipeline.pipelineCode" />
              </el-select>
            </el-form-item>
            <el-form-item v-if="commitForm.scopeType === 'owner'" label="负责人">
              <tenant-member-select v-if="commitForm.scopeType === 'owner'" v-model="commitForm.ownerUserId" placeholder="默认本人" />
            </el-form-item>
            <el-form-item v-if="commitForm.scopeType === 'department'" label="部门">
              <tenant-department-select v-if="commitForm.scopeType === 'department'" v-model="commitForm.departmentId" placeholder="请选择部门" />
            </el-form-item>
          </div>

          <div class="amount-grid">
            <el-form-item label="承诺金额">
              <el-input v-model.trim="commitForm.commitAmountCent" placeholder="金额，单位分" />
            </el-form-item>
            <el-form-item label="最佳金额">
              <el-input v-model.trim="commitForm.bestCaseAmountCent" placeholder="金额，单位分" />
            </el-form-item>
            <el-form-item label="保守金额">
              <el-input v-model.trim="commitForm.conservativeAmountCent" placeholder="金额，单位分" />
            </el-form-item>
          </div>

          <el-form-item label="备注">
            <el-input
              v-model.trim="commitForm.note"
              type="textarea"
              :rows="4"
              maxlength="500"
              show-word-limit
              placeholder="本周期关键判断"
            />
          </el-form-item>

          <div class="form-actions">
            <el-button type="primary" icon="el-icon-check" :loading="submitting" @click="submitForecastCommit">提交预测</el-button>
            <el-button icon="el-icon-refresh-left" @click="resetCommitForm">重置</el-button>
          </div>
        </el-form>
      </section>

      <section class="forecast-result-panel">
        <div class="panel-head">
          <h2>提交结果</h2>
          <span>{{ lastCommitResult ? periodText(lastCommitResult) : '待提交' }}</span>
        </div>
        <div v-if="lastCommitResult" class="result-summary">
          <div>
            <span>快照商机</span>
            <strong>{{ lastCommitResult.snapshotCount || 0 }}</strong>
          </div>
          <div>
            <span>开放金额</span>
            <strong>{{ formatMoney(lastCommitResult.openAmountCent) }}</strong>
          </div>
          <div>
            <span>预测金额</span>
            <strong>{{ formatMoney(lastCommitResult.forecastAmountCent) }}</strong>
          </div>
          <div>
            <span>提交范围</span>
            <strong>{{ scopeLabel(lastCommitResult.scopeType) }}</strong>
          </div>
        </div>
        <div v-else class="empty-result">
          <span>暂无提交结果</span>
        </div>
      </section>
    </div>
  </section>
</template>

<script>
import TenantDepartmentSelect from '../components/crm/TenantDepartmentSelect.vue'
import TenantMemberSelect from '../components/crm/TenantMemberSelect.vue'
import {
  fetchTenantSalesProcess,
  submitTenantOpportunityForecastCommit
} from '../api/tenant'

export default {
  name: 'TenantForecastCommit',
  components: {
    TenantDepartmentSelect,
    TenantMemberSelect
  },
  data() {
    return {
      loadingPipelines: false,
      submitting: false,
      errorMessage: '',
      lastCommitResult: null,
      pipelines: [
        { pipelineCode: 'default', pipelineName: '默认销售流程' }
      ],
      periodOptions: [
        { value: 'month', label: '月度' },
        { value: 'quarter', label: '季度' },
        { value: 'year', label: '年度' }
      ],
      scopeOptions: [
        { value: 'owner', label: '本人/负责人' },
        { value: 'department', label: '部门范围' },
        { value: 'tenant', label: '授权全局范围' }
      ],
      commitForm: this.defaultCommitForm()
    }
  },
  computed: {
    // 按当前角色收窄前端可选范围，安全边界仍以后端角色数据范围为准。
    availableScopeOptions() {
      const roleCode = (this.$store.state.user || {}).roleCode
      if (roleCode === 'department_manager') {
        return this.scopeOptions.filter(item => item.value !== 'tenant')
      }
      if (['owner', 'admin', 'tenant_admin'].indexOf(roleCode) >= 0) {
        return this.scopeOptions
      }
      return this.scopeOptions.filter(item => item.value === 'owner')
    }
  },
  created() {
    this.loadSalesProcess()
  },
  methods: {
    // 构造默认预测提交表单，周期键跟随当前日期生成。
    defaultCommitForm() {
      return {
        periodType: 'month',
        periodKey: this.defaultPeriodKey('month'),
        scopeType: 'owner',
        ownerUserId: '',
        departmentId: '',
        pipelineCode: 'default',
        commitAmountCent: '',
        bestCaseAmountCent: '',
        conservativeAmountCent: '',
        note: ''
      }
    },
    // 加载销售管道，提交快照的管道编码来自服务端销售流程配置。
    async loadSalesProcess() {
      this.loadingPipelines = true
      try {
        const response = await fetchTenantSalesProcess()
        const process = response.data.data || {}
        const pipelines = Array.isArray(process.pipelines) ? process.pipelines : []
        this.pipelines = pipelines.length
          ? pipelines.map(item => ({
            pipelineCode: item.pipelineCode,
            pipelineName: item.pipelineName
          }))
          : [{ pipelineCode: 'default', pipelineName: process.pipelineName || '默认销售流程' }]
        if (!this.pipelines.some(item => item.pipelineCode === this.commitForm.pipelineCode)) {
          this.commitForm.pipelineCode = this.pipelines[0].pipelineCode
        }
      } catch (error) {
        this.pipelines = [{ pipelineCode: 'default', pipelineName: '默认销售流程' }]
      } finally {
        this.loadingPipelines = false
      }
    },
    // 周期类型变化时自动补齐符合后端格式的周期键。
    onPeriodTypeChange(periodType) {
      this.commitForm.periodKey = this.defaultPeriodKey(periodType)
    },
    // 范围变化时清理不再适用的负责人或部门字段，避免多余字段干扰服务端收敛。
    onScopeChange(scopeType) {
      if (scopeType !== 'owner') {
        this.commitForm.ownerUserId = ''
      }
      if (scopeType !== 'department') {
        this.commitForm.departmentId = ''
      }
    },
    // 提交前执行基础表单校验，最终越权和金额规则仍以后端服务为准。
    async submitForecastCommit() {
      if (!this.validateCommitForm()) {
        return
      }
      this.submitting = true
      this.errorMessage = ''
      try {
        const response = await submitTenantOpportunityForecastCommit(this.commitPayload())
        this.lastCommitResult = response.data.data || null
        this.$message.success('预测提交已保存')
      } catch (error) {
        this.errorMessage = '预测提交失败'
      } finally {
        this.submitting = false
      }
    },
    // 校验周期和金额格式，减少明显无效请求。
    validateCommitForm() {
      if (!this.periodKeyValid(this.commitForm.periodType, this.commitForm.periodKey)) {
        this.errorMessage = '预测周期格式不正确'
        return false
      }
      if (this.commitForm.commitAmountCent === '' || Number(this.commitForm.commitAmountCent) < 0) {
        this.errorMessage = '承诺金额必须大于等于 0'
        return false
      }
      if (!this.optionalAmountValid(this.commitForm.bestCaseAmountCent) ||
          !this.optionalAmountValid(this.commitForm.conservativeAmountCent)) {
        this.errorMessage = '最佳和保守金额必须大于等于 0'
        return false
      }
      return true
    },
    // 组装提交载荷，只传 forecast commit 白名单字段，不传租户编号。
    commitPayload() {
      return {
        periodType: this.commitForm.periodType,
        periodKey: this.commitForm.periodKey,
        scopeType: this.commitForm.scopeType,
        ownerUserId: this.commitForm.scopeType === 'owner' ? this.commitForm.ownerUserId : null,
        departmentId: this.commitForm.scopeType === 'department' ? this.commitForm.departmentId : null,
        pipelineCode: this.commitForm.pipelineCode,
        commitAmountCent: Number(this.commitForm.commitAmountCent || 0),
        bestCaseAmountCent: this.amountOrNull(this.commitForm.bestCaseAmountCent),
        conservativeAmountCent: this.amountOrNull(this.commitForm.conservativeAmountCent),
        note: this.commitForm.note
      }
    },
    // 重置表单但保留最近一次提交结果，便于连续提交不同范围。
    resetCommitForm() {
      this.commitForm = this.defaultCommitForm()
      this.errorMessage = ''
    },
    // 根据周期类型生成当前周期键。
    defaultPeriodKey(periodType) {
      const now = new Date()
      const year = now.getFullYear()
      const month = String(now.getMonth() + 1).padStart(2, '0')
      if (periodType === 'quarter') {
        return `${year}-Q${Math.floor(now.getMonth() / 3) + 1}`
      }
      if (periodType === 'year') {
        return String(year)
      }
      return `${year}-${month}`
    },
    // 判断周期键是否符合后端允许的月、季、年格式。
    periodKeyValid(periodType, periodKey) {
      if (periodType === 'month') {
        return /^\d{4}-(0[1-9]|1[0-2])$/.test(periodKey)
      }
      if (periodType === 'quarter') {
        return /^\d{4}-Q[1-4]$/.test(periodKey)
      }
      return /^\d{4}$/.test(periodKey)
    },
    // 校验可选金额，空值表示不提交该区间。
    optionalAmountValid(value) {
      return value === '' || Number(value) >= 0
    },
    // 转换可选金额，空字符串保留为空以便后端按默认值处理。
    amountOrNull(value) {
      return value === '' ? null : Number(value)
    },
    scopeLabel(value) {
      const current = this.scopeOptions.find(item => item.value === value)
      return current ? current.label : value
    },
    periodText(row) {
      return `${row.periodType || this.commitForm.periodType} ${row.periodKey || this.commitForm.periodKey}`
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
.tenant-forecast-commit {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.forecast-header {
  align-items: flex-start;
}

.header-actions {
  display: flex;
  gap: 8px;
}

.forecast-state {
  margin: 0;
}

.forecast-layout {
  display: grid;
  grid-template-columns: minmax(0, 1.4fr) minmax(300px, 0.8fr);
  gap: 16px;
  align-items: start;
}

.forecast-form-panel,
.forecast-result-panel {
  padding: 16px;
  background: #ffffff;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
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

.form-grid,
.amount-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.amount-grid {
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.full-field {
  width: 100%;
}

.form-actions {
  display: flex;
  gap: 8px;
}

.result-summary {
  display: grid;
  gap: 12px;
}

.result-summary div,
.empty-result {
  display: flex;
  align-items: center;
  justify-content: space-between;
  min-height: 44px;
  padding: 10px 0;
  border-bottom: 1px solid #eef2f7;
}

.result-summary span,
.empty-result span {
  color: #64748b;
  font-size: 13px;
}

.result-summary strong {
  color: #111827;
  font-size: 18px;
}

@media (max-width: 900px) {
  .forecast-layout,
  .form-grid,
  .amount-grid {
    grid-template-columns: 1fr;
  }

  .header-actions,
  .form-actions {
    flex-direction: column;
  }
}
</style>
