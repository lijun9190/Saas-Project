<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">CRM 销售管理</p>
        <h1>销售工作台</h1>
      </div>
      <el-button
        v-if="canUseTenantButton('crm.opportunity.create') && !featureLocked"
        type="primary"
        icon="el-icon-plus"
        @click="openOpportunityDialog"
      >新增商机</el-button>
    </div>

    <el-alert
      v-if="featureLocked"
      class="workbench-alert"
      title="当前套餐未开通销售工作台，升级到基础版后可使用销售漏斗、商机和跟进待办。"
      type="warning"
      :closable="false"
      show-icon
    />

    <div v-else v-loading="loading" class="workbench-body">
      <div class="metric-grid">
        <div class="metric">
          <span>当前套餐</span>
          <strong>{{ summary.planName || '-' }}</strong>
        </div>
        <div class="metric">
          <span>推进中商机</span>
          <strong>{{ summary.openCount || 0 }}</strong>
        </div>
        <div class="metric">
          <span>预计成交金额</span>
          <strong>{{ formatMoney(summary.openAmountCent) }}</strong>
        </div>
      </div>

      <el-alert
        v-if="summary.professionalAnalytics === false"
        class="workbench-alert"
        title="基础版已开放商机、漏斗和今日跟进；专业版可查看团队排行、逾期风险和赢单金额。"
        type="info"
        :closable="false"
        show-icon
      />

      <div class="workbench-grid">
        <el-card shadow="never" class="workbench-card">
          <div slot="header" class="card-head">
            <strong>销售漏斗</strong>
            <span>按商机阶段统计数量和金额。</span>
          </div>
          <div class="funnel-list">
            <div v-for="stage in summary.stageStats" :key="stage.stage" class="funnel-row">
              <div>
                <strong>{{ stage.stageName }}</strong>
                <span>{{ stage.count }} 个商机</span>
              </div>
              <em>{{ formatMoney(stage.amountCent) }}</em>
            </div>
          </div>
        </el-card>

        <el-card shadow="never" class="workbench-card">
          <div slot="header" class="card-head">
            <strong>今日跟进</strong>
            <span>包含今天应跟进和已经逾期的商机。</span>
          </div>
          <el-table :data="summary.todayFollows" size="small" empty-text="暂无今日跟进">
            <el-table-column prop="name" label="商机" min-width="140" />
            <el-table-column prop="ownerName" label="负责人" width="110" />
            <el-table-column label="状态" width="90">
              <template slot-scope="scope">
                <el-tag :type="scope.row.overdue ? 'danger' : 'success'" size="mini">
                  {{ scope.row.overdue ? '已逾期' : '今日' }}
                </el-tag>
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </div>

      <div v-if="summary.professionalAnalytics" class="workbench-grid">
        <el-card shadow="never" class="workbench-card">
          <div slot="header" class="card-head">
            <strong>团队业绩</strong>
            <span>专业版按负责人聚合推进中和已赢单金额。</span>
          </div>
          <el-table :data="summary.ownerStats" size="small" empty-text="暂无团队商机">
            <el-table-column prop="ownerName" label="负责人" min-width="120" />
            <el-table-column prop="openCount" label="推进中" width="90" />
            <el-table-column label="预计金额" min-width="110">
              <template slot-scope="scope">{{ formatMoney(scope.row.openAmountCent) }}</template>
            </el-table-column>
            <el-table-column label="赢单金额" min-width="110">
              <template slot-scope="scope">{{ formatMoney(scope.row.wonAmountCent) }}</template>
            </el-table-column>
          </el-table>
        </el-card>

        <el-card shadow="never" class="workbench-card">
          <div slot="header" class="card-head">
            <strong>过程风险</strong>
            <span>用逾期跟进暴露销售管理风险。</span>
          </div>
          <div class="risk-grid">
            <div>
              <span>逾期跟进</span>
              <strong>{{ summary.overdueCount || 0 }}</strong>
            </div>
            <div>
              <span>已赢单金额</span>
              <strong>{{ formatMoney(summary.wonAmountCent) }}</strong>
            </div>
          </div>
        </el-card>
      </div>

      <el-card shadow="never" class="workbench-card">
        <div slot="header" class="card-head">
          <strong>商机列表</strong>
          <span>商机用于承载金额、阶段、预计成交和下次跟进。</span>
        </div>
        <el-table :data="opportunities" stripe empty-text="暂无商机">
          <el-table-column prop="name" label="商机名称" min-width="160" />
          <el-table-column prop="stageName" label="阶段" width="110" />
          <el-table-column label="金额" width="120">
            <template slot-scope="scope">{{ formatMoney(scope.row.amountCent) }}</template>
          </el-table-column>
          <el-table-column prop="ownerName" label="负责人" width="110" />
          <el-table-column prop="expectedCloseDate" label="预计成交" width="130" />
          <el-table-column label="操作" width="180">
            <template slot-scope="scope">
              <el-select
                v-if="canUseTenantButton('crm.opportunity.stage')"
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
    </div>

    <el-dialog title="新增商机" :visible.sync="opportunityDialog.visible" width="460px">
      <el-form ref="opportunityForm" :model="opportunityDialog.form" :rules="rules" label-width="100px">
        <el-form-item label="客户" prop="customerId">
          <el-select v-model="opportunityDialog.form.customerId" filterable class="full-field" placeholder="选择客户">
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
        <el-button type="primary" :loading="opportunityDialog.submitting" @click="createOpportunity">保存</el-button>
      </span>
    </el-dialog>
  </section>
</template>

<script>
import {
  createTenantOpportunity,
  fetchTenantCustomers,
  fetchTenantOpportunities,
  fetchTenantSalesWorkbench,
  updateTenantOpportunityStage
} from '../api/tenant'
import buttonPermissionHelper from '../utils/buttonPermissions'

export default {
  name: 'SalesWorkbench',
  data() {
    return {
      loading: false,
      featureLocked: false,
      summary: {
        stageStats: [],
        todayFollows: [],
        ownerStats: []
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
    await this.loadWorkbench()
  },
  methods: {
    // 按服务端按钮权限摘要控制商机操作入口，实际写入仍由后端权限和套餐校验兜底。
    canUseTenantButton(buttonCode) {
      return buttonPermissionHelper.canUseButton(
        this.$store.state.tenantButtonPermissions,
        buttonCode,
        this.$store.state.tenantPermissions
      )
    },
    // 加载销售工作台和商机列表，免费版返回套餐锁定提示。
    async loadWorkbench() {
      this.loading = true
      this.featureLocked = false
      try {
        const summaryResponse = await fetchTenantSalesWorkbench()
        const opportunityResponse = await fetchTenantOpportunities()
        this.summary = summaryResponse.data.data || {}
        this.opportunities = opportunityResponse.data.data || []
      } catch (error) {
        const message = error.response && error.response.data && error.response.data.message
        if (message === '当前套餐未开通销售工作台') {
          this.featureLocked = true
          return
        }
        this.$message.error(message || '销售工作台加载失败')
      } finally {
        this.loading = false
      }
    },
    // 打开新增商机弹窗前加载客户列表，客户范围仍由后端登录态限制。
    async openOpportunityDialog() {
      try {
        const response = await fetchTenantCustomers()
        this.customers = response.data.data || []
      } catch (error) {
        this.customers = []
        this.$message.error('客户列表加载失败')
      }
      this.opportunityDialog.form = {
        customerId: null,
        name: '',
        amountYuan: 0,
        stage: 'qualified',
        expectedCloseDate: '',
        nextFollowAt: ''
      }
      this.opportunityDialog.visible = true
      this.$nextTick(() => {
        if (this.$refs.opportunityForm) {
          this.$refs.opportunityForm.clearValidate()
        }
      })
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
        await this.loadWorkbench()
      } finally {
        this.opportunityDialog.submitting = false
      }
    },
    // 阶段推进会同步影响漏斗、赢单和输单统计。
    async changeStage(row, stage) {
      try {
        await updateTenantOpportunityStage(row.id, { stage })
        this.$message.success('商机阶段已更新')
        await this.loadWorkbench()
      } catch (error) {
        this.$message.error('商机阶段更新失败')
        await this.loadWorkbench()
      }
    },
    formatMoney(amountCent) {
      const amount = Number(amountCent || 0) / 100
      return `${amount.toLocaleString('zh-CN', { minimumFractionDigits: 0, maximumFractionDigits: 0 })} 元`
    }
  }
}
</script>

<style scoped>
.workbench-body {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.workbench-alert {
  margin-bottom: 16px;
}

.workbench-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: 18px;
}

.workbench-card {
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

.funnel-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.funnel-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 0;
  border-bottom: 1px solid #edf2f7;
}

.funnel-row:last-child {
  border-bottom: none;
}

.funnel-row div {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.funnel-row span,
.risk-grid span {
  color: #64748b;
  font-size: 13px;
}

.funnel-row em {
  color: #111827;
  font-style: normal;
  font-weight: 600;
}

.risk-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 14px;
}

.risk-grid div {
  padding: 14px;
  background: #f8fafc;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
}

.risk-grid strong {
  display: block;
  margin-top: 8px;
  font-size: 24px;
}

.full-field {
  width: 100%;
}

@media (max-width: 960px) {
  .workbench-grid {
    grid-template-columns: 1fr;
  }
}
</style>
