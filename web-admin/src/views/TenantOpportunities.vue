<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">CRM 商机推进</p>
        <h1>商机管理</h1>
      </div>
      <div class="page-actions">
        <el-button icon="el-icon-back" @click="openSalesWorkbench">返回工作台</el-button>
        <el-button icon="el-icon-refresh" :loading="loading" @click="loadOpportunities">刷新</el-button>
        <el-button type="primary" icon="el-icon-plus" @click="openOpportunityDialog">新增商机</el-button>
      </div>
    </div>

    <el-card shadow="never" class="opportunity-card">
      <div slot="header" class="card-head">
        <strong>商机列表</strong>
        <span>商机用于承载金额、阶段、预计成交和下次跟进。</span>
      </div>
      <el-form :inline="true" :model="opportunityFilters" size="small" class="opportunity-filters">
        <el-form-item label="阶段">
          <el-select v-model="opportunityFilters.stage" clearable placeholder="全部阶段">
            <el-option v-for="stage in stages" :key="stage.value" :label="stage.label" :value="stage.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="opportunityFilters.status" clearable placeholder="全部状态">
            <el-option label="推进中" value="open" />
            <el-option label="赢单" value="won" />
            <el-option label="输单" value="lost" />
          </el-select>
        </el-form-item>
        <el-form-item label="金额">
          <el-input-number v-model="opportunityFilters.minAmountYuan" :min="0" :step="1000" placeholder="最低" />
          <span class="filter-separator">-</span>
          <el-input-number v-model="opportunityFilters.maxAmountYuan" :min="0" :step="1000" placeholder="最高" />
        </el-form-item>
        <el-form-item label="预计成交">
          <el-date-picker
            v-model="opportunityFilters.expectedCloseRange"
            type="daterange"
            value-format="yyyy-MM-dd"
            range-separator="至"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="applyOpportunityFilters">筛选</el-button>
          <el-button @click="resetOpportunityFilters">重置</el-button>
        </el-form-item>
      </el-form>
      <el-table v-loading="loading" :data="opportunities" stripe empty-text="暂无商机">
        <el-table-column prop="name" label="商机名称" min-width="160" />
        <el-table-column prop="stageName" label="阶段" width="110" />
        <el-table-column label="金额" width="120">
          <template slot-scope="scope">{{ formatMoney(scope.row.amountCent) }}</template>
        </el-table-column>
        <el-table-column prop="ownerName" label="负责人" width="110" />
        <el-table-column prop="expectedCloseDate" label="预计成交" width="130" />
        <el-table-column label="操作" width="180">
          <template slot-scope="scope">
            <el-button type="text" size="mini" @click="openEditOpportunityDialog(scope.row)">编辑</el-button>
            <el-select
              v-model="scope.row.stage"
              size="mini"
              @change="stage => changeStage(scope.row, stage)"
            >
              <el-option v-for="stage in stages" :key="stage.value" :label="stage.label" :value="stage.value" />
            </el-select>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog :title="opportunityDialog.mode === 'edit' ? '编辑商机' : '新增商机'" :visible.sync="opportunityDialog.visible" width="460px">
      <el-form ref="opportunityForm" :model="opportunityDialog.form" :rules="rules" label-width="100px">
        <el-form-item label="客户" prop="customerId">
          <el-select
            v-model="opportunityDialog.form.customerId"
            :disabled="opportunityDialog.mode === 'edit'"
            filterable
            class="full-field"
            placeholder="选择客户"
          >
            <el-option v-for="customer in customers" :key="customer.id" :label="customer.name" :value="customer.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="商机名称" prop="name">
          <el-input v-model.trim="opportunityDialog.form.name" maxlength="128" placeholder="例如：年度 CRM 采购" />
        </el-form-item>
        <el-form-item label="预计金额" prop="amountYuan">
          <el-input-number v-model="opportunityDialog.form.amountYuan" :min="0" :step="1000" class="full-field" />
        </el-form-item>
        <el-form-item label="阶段" prop="stage">
          <el-select v-model="opportunityDialog.form.stage" class="full-field">
            <el-option v-for="stage in openStages" :key="stage.value" :label="stage.label" :value="stage.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="预计成交日">
          <el-date-picker v-model="opportunityDialog.form.expectedCloseDate" value-format="yyyy-MM-dd" class="full-field" />
        </el-form-item>
        <el-form-item label="下次跟进">
          <el-date-picker
            v-model="opportunityDialog.form.nextFollowAt"
            type="datetime"
            value-format="yyyy-MM-ddTHH:mm:ss"
            class="full-field"
          />
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button @click="opportunityDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="opportunityDialog.submitting" @click="saveOpportunity">保存</el-button>
      </span>
    </el-dialog>
  </section>
</template>

<script>
import {
  createTenantOpportunity,
  fetchTenantCustomers,
  fetchTenantOpportunities,
  updateTenantOpportunity,
  updateTenantOpportunityStage
} from '../api/tenant'
import { buildPlanLimitMessageFromError } from '../utils/planLimitMessages'

export default {
  name: 'TenantOpportunities',
  data() {
    return {
      loading: false,
      opportunityFilters: {
        stage: '',
        status: '',
        minAmountYuan: null,
        maxAmountYuan: null,
        expectedCloseRange: []
      },
      opportunities: [],
      customers: [],
      stages: [
        { label: '需求确认', value: 'qualified' },
        { label: '报价方案', value: 'proposal' },
        { label: '谈判推进', value: 'negotiation' },
        { label: '赢单', value: 'won' },
        { label: '输单', value: 'lost' }
      ],
      opportunityDialog: {
        visible: false,
        submitting: false,
        mode: 'create',
        editingId: null,
        form: {
          customerId: null,
          name: '',
          amountYuan: 0,
          stage: 'qualified',
          expectedCloseDate: '',
          nextFollowAt: ''
        }
      },
      rules: {
        customerId: [{ required: true, message: '请选择客户', trigger: 'change' }],
        name: [{ required: true, message: '请输入商机名称', trigger: 'blur' }],
        amountYuan: [{ required: true, message: '请输入预计金额', trigger: 'change' }],
        stage: [{ required: true, message: '请选择阶段', trigger: 'change' }]
      }
    }
  },
  computed: {
    openStages() {
      return this.stages.filter(stage => stage.value !== 'won' && stage.value !== 'lost')
    }
  },
  async created() {
    await this.loadOpportunities()
    await this.openOpportunityDialogFromRoute()
  },
  methods: {
    // 按筛选条件加载商机列表，普通销售伪造负责人等范围扩展参数仍由后端忽略。
    async loadOpportunities() {
      this.loading = true
      try {
        const response = await fetchTenantOpportunities(this.buildOpportunityParams())
        this.opportunities = response.data.data || []
      } catch (error) {
        const message = error.response && error.response.data && error.response.data.message
        this.opportunities = []
        this.$message.error(message || '商机列表加载失败')
      } finally {
        this.loading = false
      }
    },
    // 组装商机查询参数，只提交实际填写的筛选项，租户和负责人范围由后端决定。
    buildOpportunityParams() {
      const filters = this.opportunityFilters
      const params = {}
      if (filters.stage) {
        params.stage = filters.stage
      }
      if (filters.status) {
        params.status = filters.status
      }
      if (filters.minAmountYuan !== null && filters.minAmountYuan !== undefined) {
        params.minAmountCent = Math.round(Number(filters.minAmountYuan || 0) * 100)
      }
      if (filters.maxAmountYuan !== null && filters.maxAmountYuan !== undefined) {
        params.maxAmountCent = Math.round(Number(filters.maxAmountYuan || 0) * 100)
      }
      if (filters.expectedCloseRange && filters.expectedCloseRange.length === 2) {
        params.expectedCloseStart = filters.expectedCloseRange[0]
        params.expectedCloseEnd = filters.expectedCloseRange[1]
      }
      return params
    },
    async applyOpportunityFilters() {
      await this.loadOpportunities()
    },
    async resetOpportunityFilters() {
      this.opportunityFilters = {
        stage: '',
        status: '',
        minAmountYuan: null,
        maxAmountYuan: null,
        expectedCloseRange: []
      }
      await this.loadOpportunities()
    },
    // 打开新增商机弹窗前加载客户列表，客户范围仍由后端登录态限制。
    async openOpportunityDialog(preset = {}) {
      try {
        const response = await fetchTenantCustomers()
        this.customers = response.data.data || []
      } catch (error) {
        this.customers = []
        this.$message.error('客户列表加载失败')
      }
      this.opportunityDialog.form = {
        customerId: preset.customerId || null,
        name: preset.name || '',
        amountYuan: 0,
        stage: 'qualified',
        expectedCloseDate: '',
        nextFollowAt: ''
      }
      this.opportunityDialog.mode = 'create'
      this.opportunityDialog.editingId = null
      this.opportunityDialog.visible = true
      this.$nextTick(() => {
        if (this.$refs.opportunityForm) {
          this.$refs.opportunityForm.clearValidate()
        }
      })
    },
    // 从线索转客户连续动作进入时，自动打开商机弹窗并预选刚创建的客户。
    async openOpportunityDialogFromRoute() {
      if (this.$route.query.createOpportunity !== '1') {
        return
      }
      const customerId = this.$route.query.customerId ? Number(this.$route.query.customerId) : null
      const customerName = this.$route.query.customerName || ''
      await this.openOpportunityDialog({
        customerId,
        name: customerName ? `${customerName} 商机` : ''
      })
    },
    // 打开编辑弹窗时保留原客户归属，只允许改销售推进字段。
    async openEditOpportunityDialog(row) {
      if (!this.customers.length) {
        try {
          const response = await fetchTenantCustomers()
          this.customers = response.data.data || []
        } catch (error) {
          this.customers = []
        }
      }
      this.opportunityDialog.mode = 'edit'
      this.opportunityDialog.editingId = row.id
      this.opportunityDialog.form = {
        customerId: row.customerId,
        name: row.name,
        amountYuan: Number(row.amountCent || 0) / 100,
        stage: row.stage,
        expectedCloseDate: row.expectedCloseDate || '',
        nextFollowAt: row.nextFollowAt || ''
      }
      this.opportunityDialog.visible = true
      this.$nextTick(() => {
        if (this.$refs.opportunityForm) {
          this.$refs.opportunityForm.clearValidate()
        }
      })
    },
    async saveOpportunity() {
      if (this.opportunityDialog.mode === 'edit') {
        await this.updateOpportunity()
        return
      }
      await this.createOpportunity()
    },
    // 创建商机时前端只提交业务字段，租户、负责人权限和套餐由后端判断。
    async createOpportunity() {
      await this.$refs.opportunityForm.validate()
      this.opportunityDialog.submitting = true
      try {
        const form = this.opportunityDialog.form
        await createTenantOpportunity({
          customerId: form.customerId,
          name: form.name,
          amountCent: Math.round(Number(form.amountYuan || 0) * 100),
          stage: form.stage,
          expectedCloseDate: form.expectedCloseDate || null,
          nextFollowAt: form.nextFollowAt || null
        })
        this.$message.success('商机已创建')
        this.opportunityDialog.visible = false
        await this.loadOpportunities()
      } catch (error) {
        this.showPlanLimitError(error, '商机创建失败')
      } finally {
        this.opportunityDialog.submitting = false
      }
    },
    // 编辑商机只提交可变销售字段，客户和负责人归属由后端原记录控制。
    async updateOpportunity() {
      await this.$refs.opportunityForm.validate()
      this.opportunityDialog.submitting = true
      try {
        const form = this.opportunityDialog.form
        await updateTenantOpportunity(this.opportunityDialog.editingId, {
          name: form.name,
          amountCent: Math.round(Number(form.amountYuan || 0) * 100),
          stage: form.stage,
          expectedCloseDate: form.expectedCloseDate || null,
          nextFollowAt: form.nextFollowAt || null
        })
        this.$message.success('商机已更新')
        this.opportunityDialog.visible = false
        await this.loadOpportunities()
      } finally {
        this.opportunityDialog.submitting = false
      }
    },
    // 阶段推进会同步影响漏斗、赢单和输单统计，报表中心后续刷新可看到新结果。
    async changeStage(row, stage) {
      try {
        await updateTenantOpportunityStage(row.id, { stage })
        this.$message.success('商机阶段已更新')
        await this.loadOpportunities()
      } catch (error) {
        this.$message.error('商机阶段更新失败')
        await this.loadOpportunities()
      }
    },
    // 返回销售工作台查看今日任务、风险摘要和行动入口。
    openSalesWorkbench() {
      this.$router.push({
        path: '/tenant/crm/sales-workbench'
      })
    },
    formatMoney(amountCent) {
      const amount = Number(amountCent || 0) / 100
      return `${amount.toLocaleString('zh-CN', { minimumFractionDigits: 0, maximumFractionDigits: 0 })} 元`
    },
    // 展示套餐限制或普通业务错误，新增和编辑失败都用统一提示。
    showPlanLimitError(error, fallback) {
      this.$message.error(buildPlanLimitMessageFromError(error, fallback))
    }
  }
}
</script>

<style scoped>
.opportunity-card {
  border: 1px solid #e5e7eb;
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

.opportunity-filters {
  margin-bottom: 12px;
  padding: 10px 0 2px;
  border-bottom: 1px solid #edf2f7;
}

.filter-separator {
  display: inline-block;
  margin: 0 6px;
  color: #64748b;
}

.full-field {
  width: 100%;
}
</style>
