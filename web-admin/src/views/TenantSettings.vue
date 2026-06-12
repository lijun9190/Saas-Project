<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">租户后台</p>
        <h1>企业设置</h1>
      </div>
      <el-button type="primary" :loading="saving" @click="submitForm">保存资料</el-button>
    </div>

    <el-card shadow="never" class="settings-card" v-loading="loading">
      <div slot="header" class="card-head">
        <div>
          <strong>企业基础资料</strong>
          <p>以下资料将用于企业后台展示、运营联系和后续订阅服务跟进。</p>
        </div>
      </div>

      <el-form ref="form" :model="form" :rules="rules" label-width="110px">
        <el-row :gutter="20">
          <el-col :xs="24" :md="12">
            <el-form-item label="企业名称" prop="name">
              <el-input v-model.trim="form.name" maxlength="128" placeholder="请输入企业名称" />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :md="12">
            <el-form-item label="所属行业" prop="industry">
              <el-input v-model.trim="form.industry" maxlength="64" placeholder="如：企业服务、制造业" />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :md="12">
            <el-form-item label="企业规模" prop="companySize">
              <el-select v-model="form.companySize" placeholder="请选择企业规模" clearable class="full-width">
                <el-option label="1-10人" value="1-10人" />
                <el-option label="11-50人" value="11-50人" />
                <el-option label="51-200人" value="51-200人" />
                <el-option label="201-500人" value="201-500人" />
                <el-option label="500人以上" value="500人以上" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :xs="24" :md="12">
            <el-form-item label="联系人" prop="contactName">
              <el-input v-model.trim="form.contactName" maxlength="64" placeholder="请输入联系人姓名" />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :md="12">
            <el-form-item label="联系电话" prop="contactPhone">
              <el-input v-model.trim="form.contactPhone" maxlength="32" placeholder="请输入联系电话" />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :md="12">
            <el-form-item label="联系邮箱" prop="contactEmail">
              <el-input v-model.trim="form.contactEmail" maxlength="128" placeholder="请输入联系邮箱" />
            </el-form-item>
          </el-col>
          <el-col :xs="24">
            <el-form-item label="联系地址" prop="address">
              <el-input
                v-model.trim="form.address"
                type="textarea"
                :rows="3"
                maxlength="255"
                show-word-limit
                placeholder="请输入企业联系地址"
              />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
    </el-card>

    <el-card shadow="never" class="settings-card subscription-card" v-loading="subscriptionLoading">
      <div slot="header" class="card-head">
        <div>
          <strong>当前套餐</strong>
          <p>展示当前企业订阅、权益摘要、用量和到期提醒，本轮不支持在线支付。</p>
        </div>
      </div>
      <div class="subscription-summary">
        <div class="subscription-main">
          <div>
            <span>套餐</span>
            <strong>{{ subscriptionSummary.planName || '-' }}</strong>
          </div>
          <div>
            <span>订阅状态</span>
            <strong>{{ subscriptionStatusText(subscriptionStatus.status) }}</strong>
          </div>
          <div>
            <span>到期时间</span>
            <strong>{{ formatTime(subscriptionStatus.endedAt || subscriptionStatus.expiresAt) }}</strong>
          </div>
          <div>
            <span>到期提醒</span>
            <strong>{{ formatTime(subscriptionStatus.renewalReminderAt) }}</strong>
          </div>
        </div>
        <div class="subscription-block">
          <div class="section-bar">
            <strong>用量</strong>
          </div>
          <div class="usage-grid">
            <div v-for="item in subscriptionUsageRows" :key="item.label">
              <span>{{ item.label }}</span>
              <strong>{{ item.used }} / {{ item.limit }}{{ item.unit || '' }}</strong>
            </div>
          </div>
        </div>
        <div class="subscription-block">
          <div class="section-bar">
            <strong>权益摘要</strong>
          </div>
          <div class="entitlement-grid">
            <div v-for="item in subscriptionEntitlements" :key="item.label">
              <span>{{ item.label }}</span>
              <el-tag size="mini" :type="item.enabled ? 'success' : 'info'">
                {{ item.enabled ? '已开通' : '未开通' }}
              </el-tag>
              <strong>{{ entitlementValueText(item) }}</strong>
            </div>
          </div>
        </div>
      </div>
    </el-card>

    <el-card shadow="never" class="settings-card sales-process-card" v-loading="salesProcessLoading">
      <div slot="header" class="card-head sales-process-head">
        <div>
          <strong>销售流程</strong>
          <p>维护商机阶段、赢率和输单原因，保存后会立即影响商机新建、筛选和阶段推进。</p>
        </div>
        <el-button type="primary" icon="el-icon-check" :loading="salesProcessSaving" @click="submitSalesProcess">
          保存流程
        </el-button>
      </div>

      <el-form label-width="100px">
        <el-form-item label="销售管道">
          <div class="pipeline-editor">
            <el-select v-model="activePipelineCode" class="pipeline-select" @change="ensureCurrentPipelineStage">
              <el-option
                v-for="pipeline in salesProcessForm.pipelines"
                :key="pipeline.pipelineCode"
                :label="pipeline.pipelineName"
                :value="pipeline.pipelineCode"
              />
            </el-select>
            <el-button size="mini" icon="el-icon-plus" @click="addPipeline">新增管道</el-button>
            <el-button size="mini" type="text" @click="removePipeline">删除管道</el-button>
          </div>
        </el-form-item>
        <el-form-item label="管道编码">
          <el-input v-model.trim="currentPipeline.pipelineCode" disabled maxlength="64" />
        </el-form-item>
        <el-form-item label="管道名称">
          <el-input v-model.trim="currentPipeline.pipelineName" maxlength="128" placeholder="默认销售流程" />
        </el-form-item>
      </el-form>

      <div class="process-section">
        <div class="section-bar">
          <strong>商机阶段</strong>
          <el-button size="mini" icon="el-icon-plus" @click="addStage">新增阶段</el-button>
        </div>
        <el-table :data="currentPipeline.stages" border size="small" empty-text="暂无阶段">
          <el-table-column label="编码" min-width="120">
            <template slot-scope="scope">
              <el-input v-model.trim="scope.row.stageCode" size="mini" maxlength="64" />
            </template>
          </el-table-column>
          <el-table-column label="名称" min-width="140">
            <template slot-scope="scope">
              <el-input v-model.trim="scope.row.stageName" size="mini" maxlength="64" />
            </template>
          </el-table-column>
          <el-table-column label="类型" width="130">
            <template slot-scope="scope">
              <el-select v-model="scope.row.stageType" size="mini">
                <el-option label="推进中" value="open" />
                <el-option label="赢单" value="won" />
                <el-option label="输单" value="lost" />
              </el-select>
            </template>
          </el-table-column>
          <el-table-column label="赢率" width="130">
            <template slot-scope="scope">
              <el-input-number v-model="scope.row.winProbability" size="mini" :min="0" :max="100" :step="5" />
            </template>
          </el-table-column>
          <el-table-column label="建议停留天数" width="150">
            <template slot-scope="scope">
              <el-input-number v-model="scope.row.stayLimitDays" size="mini" :min="0" :max="365" :step="1" />
            </template>
          </el-table-column>
          <el-table-column label="推进必填字段" width="210">
            <template slot-scope="scope">
              <el-select v-model="scope.row.requiredFields" multiple size="mini" collapse-tags placeholder="无">
                <el-option label="输单原因" value="lossReason" />
                <el-option label="预计成交日" value="expectedCloseDate" />
                <el-option label="下次跟进" value="nextFollowAt" />
              </el-select>
            </template>
          </el-table-column>
          <el-table-column label="排序" width="110">
            <template slot-scope="scope">
              <el-input-number v-model="scope.row.sortOrder" size="mini" :min="0" :step="10" />
            </template>
          </el-table-column>
          <el-table-column label="操作" width="80">
            <template slot-scope="scope">
              <el-button type="text" size="mini" @click="removeStage(scope.$index)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>

      <div class="process-section">
        <div class="section-bar">
          <strong>输单原因</strong>
          <el-button size="mini" icon="el-icon-plus" @click="addLossReason">新增原因</el-button>
        </div>
        <el-table :data="salesProcessForm.lossReasons" border size="small" empty-text="暂无输单原因">
          <el-table-column label="编码" min-width="140">
            <template slot-scope="scope">
              <el-input v-model.trim="scope.row.reasonCode" size="mini" maxlength="64" />
            </template>
          </el-table-column>
          <el-table-column label="名称" min-width="160">
            <template slot-scope="scope">
              <el-input v-model.trim="scope.row.reasonName" size="mini" maxlength="128" />
            </template>
          </el-table-column>
          <el-table-column label="排序" width="120">
            <template slot-scope="scope">
              <el-input-number v-model="scope.row.sortOrder" size="mini" :min="0" :step="10" />
            </template>
          </el-table-column>
          <el-table-column label="操作" width="80">
            <template slot-scope="scope">
              <el-button type="text" size="mini" @click="removeLossReason(scope.$index)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </el-card>

    <el-card shadow="never" class="settings-card developer-settings-card">
      <div slot="header" class="card-head recycle-head">
        <div>
          <strong>业务回收站</strong>
          <p>恢复客户、线索和商机主记录。恢复前请确认影响范围，关联对象需按依赖顺序分别恢复。</p>
        </div>
        <el-button type="text" :loading="recycleLoading" @click="loadRecycleBin">刷新</el-button>
      </div>
      <el-table :data="recycleRecords" size="small" border empty-text="暂无回收站记录" v-loading="recycleLoading">
        <el-table-column prop="objectType" label="对象类型" width="110">
          <template slot-scope="{ row }">{{ recycleTypeText(row.objectType) }}</template>
        </el-table-column>
        <el-table-column prop="objectSummary" label="对象摘要" min-width="150" />
        <el-table-column prop="impactScope" label="恢复影响" min-width="280" />
        <el-table-column prop="status" label="状态" width="100">
          <template slot-scope="{ row }">{{ row.status === 'restored' ? '已恢复' : '待恢复' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="100">
          <template slot-scope="{ row }">
            <el-button type="text" size="mini" :disabled="!row.restorable" @click="restoreRecycleRecord(row)">
              恢复
            </el-button>
          </template>
        </el-table-column>
      </el-table>
      <p class="recycle-tip">若对象已存在、唯一编号冲突或商机关联客户尚未恢复，系统会阻止覆盖并保留待恢复状态，可在审计日志中查看冲突结果。</p>
    </el-card>

    <el-card shadow="never" class="settings-card developer-settings-card">
      <div slot="header" class="card-head">
        <div>
          <strong>开发者设置</strong>
          <p>管理 API Key、Webhook 和调用审计，密钥明文只在创建时展示一次。</p>
        </div>
      </div>
      <div class="developer-settings-grid">
        <div>
          <strong>API Key</strong>
          <span>按对象范围授予开放 API 读写权限。</span>
        </div>
        <div>
          <strong>Webhook</strong>
          <span>订阅线索、客户、商机、合同和工单事件，当前仅生成站内投递日志。</span>
        </div>
        <div>
          <strong>调用审计</strong>
          <span>展示最近调用路径、状态、耗时和脱敏失败原因。</span>
        </div>
      </div>
    </el-card>
  </section>
</template>

<script>
import {
  fetchTenantCurrent,
  fetchTenantCommercialSubscriptionSummary,
  fetchTenantRecycleBinRecords,
  fetchTenantSalesProcess,
  restoreTenantRecycleBinRecord,
  updateTenantCurrent,
  updateTenantSalesProcess
} from '../api/tenant'

// 构造企业设置表单默认值，避免接口字段为空时触发受控表单警告。
function createEmptyForm() {
  return {
    name: '',
    industry: '',
    companySize: '',
    contactName: '',
    contactPhone: '',
    contactEmail: '',
    address: ''
  }
}

// 构造默认销售流程，接口不可用时页面仍能展示可保存的基础阶段。
function createDefaultSalesProcessForm() {
  return {
    defaultPipelineCode: 'default',
    pipelineName: '默认销售流程',
    pipelines: [
      {
        pipelineCode: 'default',
        pipelineName: '默认销售流程',
        stages: [
          { stageCode: 'qualified', stageName: '需求确认', stageType: 'open', winProbability: 10, stayLimitDays: 14, requiredFields: [], sortOrder: 10 },
          { stageCode: 'proposal', stageName: '报价方案', stageType: 'open', winProbability: 40, stayLimitDays: 14, requiredFields: [], sortOrder: 20 },
          { stageCode: 'negotiation', stageName: '谈判推进', stageType: 'open', winProbability: 70, stayLimitDays: 14, requiredFields: [], sortOrder: 30 },
          { stageCode: 'won', stageName: '赢单', stageType: 'won', winProbability: 100, stayLimitDays: 0, requiredFields: [], sortOrder: 40 },
          { stageCode: 'lost', stageName: '输单', stageType: 'lost', winProbability: 0, stayLimitDays: 0, requiredFields: ['lossReason'], sortOrder: 50 }
        ]
      }
    ],
    stages: [
      { stageCode: 'qualified', stageName: '需求确认', stageType: 'open', winProbability: 10, stayLimitDays: 14, requiredFields: [], sortOrder: 10 },
      { stageCode: 'proposal', stageName: '报价方案', stageType: 'open', winProbability: 40, stayLimitDays: 14, requiredFields: [], sortOrder: 20 },
      { stageCode: 'negotiation', stageName: '谈判推进', stageType: 'open', winProbability: 70, stayLimitDays: 14, requiredFields: [], sortOrder: 30 },
      { stageCode: 'won', stageName: '赢单', stageType: 'won', winProbability: 100, stayLimitDays: 0, requiredFields: [], sortOrder: 40 },
      { stageCode: 'lost', stageName: '输单', stageType: 'lost', winProbability: 0, stayLimitDays: 0, requiredFields: ['lossReason'], sortOrder: 50 }
    ],
    lossReasons: []
  }
}

export default {
  name: 'TenantSettings',
  data() {
    return {
      loading: false,
      saving: false,
      form: createEmptyForm(),
      subscriptionLoading: false,
      subscriptionSummary: {
        subscription: {},
        usageRows: [],
        entitlementSummary: []
      },
      salesProcessLoading: false,
      salesProcessSaving: false,
      recycleLoading: false,
      recycleRecords: [],
      salesProcessForm: createDefaultSalesProcessForm(),
      activePipelineCode: 'default',
      rules: {
        name: [
          { required: true, message: '请输入企业名称', trigger: 'blur' }
        ],
        contactEmail: [
          { type: 'email', message: '请输入正确的联系邮箱', trigger: 'blur' }
        ]
      }
    }
  },
  computed: {
    currentPipeline() {
      const pipeline = this.salesProcessForm.pipelines.find(item => item.pipelineCode === this.activePipelineCode)
      return pipeline || this.salesProcessForm.pipelines[0]
    },
    // 当前订阅状态字段来自订阅摘要，缺失时返回空对象避免模板报错。
    subscriptionStatus() {
      return this.subscriptionSummary.subscription || {}
    },
    // 当前订阅用量行由服务端聚合，前端只做空数组兜底。
    subscriptionUsageRows() {
      return this.subscriptionSummary.usageRows || []
    },
    // 当前套餐权益摘要由服务端生成，前端不推导真实权限结果。
    subscriptionEntitlements() {
      return this.subscriptionSummary.entitlementSummary || []
    }
  },
  async created() {
    await this.loadTenantProfile()
    await this.loadCommercialSubscriptionSummary()
    await this.loadSalesProcess()
    await this.loadRecycleBin()
  },
  methods: {
    // 加载回收站安全摘要，页面不展示对象快照原文。
    async loadRecycleBin() {
      this.recycleLoading = true
      try {
        const response = await fetchTenantRecycleBinRecords()
        this.recycleRecords = response.data.data || []
      } catch (error) {
        this.recycleRecords = []
      } finally {
        this.recycleLoading = false
      }
    },
    // 二次确认后恢复真实业务对象，冲突原因沿用后端错误提示。
    async restoreRecycleRecord(row) {
      try {
        await this.$confirm(`将恢复${this.recycleTypeText(row.objectType)}“${row.objectSummary || row.objectId}”。${row.impactScope || ''}`, '确认恢复', { type: 'warning' })
        await restoreTenantRecycleBinRecord(row.recordId)
        this.$message.success('业务对象已恢复')
        await this.loadRecycleBin()
      } catch (error) {
        if (error !== 'cancel' && error !== 'close') {
          this.$message.error((error.response && error.response.data && error.response.data.message) || '恢复失败，请检查对象冲突和关联依赖')
        }
      }
    },
    // 将后端对象编码转换为页面可读名称。
    recycleTypeText(objectType) {
      return { customer: '客户', lead: '线索', opportunity: '商机' }[objectType] || objectType || '-'
    },
    // 加载当前企业资料，用于初始化企业设置表单。
    async loadTenantProfile() {
      this.loading = true
      try {
        const response = await fetchTenantCurrent()
        this.applyFormData(response.data.data)
      } finally {
        this.loading = false
      }
    },
    // 将接口返回的当前企业资料映射到页面表单，未填写字段统一显示为空字符串。
    applyFormData(data) {
      this.form = {
        name: data.name || '',
        industry: data.industry || '',
        companySize: data.companySize || '',
        contactName: data.contactName || '',
        contactPhone: data.contactPhone || '',
        contactEmail: data.contactEmail || '',
        address: data.address || ''
      }
    },
    // 加载当前租户订阅摘要，用于企业设置页只读展示套餐、权益和到期提醒。
    async loadCommercialSubscriptionSummary() {
      this.subscriptionLoading = true
      try {
        const response = await fetchTenantCommercialSubscriptionSummary()
        this.subscriptionSummary = response.data.data || {
          subscription: {},
          usageRows: [],
          entitlementSummary: []
        }
      } catch (error) {
        this.subscriptionSummary = {
          subscription: {},
          usageRows: [],
          entitlementSummary: []
        }
      } finally {
        this.subscriptionLoading = false
      }
    },
    // 提交企业资料前先做前端校验，避免无效名称和错误邮箱直接打到后端。
    submitForm() {
      this.$refs.form.validate(async valid => {
        if (!valid) {
          return
        }
        this.saving = true
        try {
          const response = await updateTenantCurrent(this.form)
          this.applyFormData(response.data.data)
          this.$message.success('企业资料已保存')
        } finally {
          this.saving = false
        }
      })
    },
    // 加载当前租户销售流程配置，阶段维护入口和商机页使用同一份配置。
    async loadSalesProcess() {
      this.salesProcessLoading = true
      try {
        const response = await fetchTenantSalesProcess()
        this.applySalesProcess(response.data.data || {})
      } catch (error) {
        this.salesProcessForm = createDefaultSalesProcessForm()
      } finally {
        this.salesProcessLoading = false
      }
    },
    // 将接口销售流程映射为可编辑表格数据，避免直接修改响应对象。
    applySalesProcess(data) {
      const fallback = createDefaultSalesProcessForm()
      const sourcePipelines = data.pipelines && data.pipelines.length
        ? data.pipelines
        : [{
            pipelineCode: data.defaultPipelineCode || 'default',
            pipelineName: data.pipelineName || fallback.pipelineName,
            stages: data.stages && data.stages.length ? data.stages : fallback.stages
          }]
      this.salesProcessForm = {
        defaultPipelineCode: data.defaultPipelineCode || fallback.defaultPipelineCode,
        pipelineName: data.pipelineName || fallback.pipelineName,
        pipelines: sourcePipelines.map(pipeline => ({
          pipelineCode: pipeline.pipelineCode || 'default',
          pipelineName: pipeline.pipelineName || '默认销售流程',
          stages: (pipeline.stages || []).map(stage => ({
            stageCode: stage.stageCode || '',
            stageName: stage.stageName || '',
            stageType: stage.stageType || 'open',
            winProbability: Number(stage.winProbability || 0),
            stayLimitDays: Number(stage.stayLimitDays == null ? 14 : stage.stayLimitDays),
            requiredFields: Array.isArray(stage.requiredFields) ? stage.requiredFields : [],
            sortOrder: Number(stage.sortOrder || 0)
          }))
        })),
        stages: (data.stages && data.stages.length ? data.stages : fallback.stages).map(stage => ({
          stageCode: stage.stageCode || '',
          stageName: stage.stageName || '',
          stageType: stage.stageType || 'open',
          winProbability: Number(stage.winProbability || 0),
          stayLimitDays: Number(stage.stayLimitDays == null ? 14 : stage.stayLimitDays),
          requiredFields: Array.isArray(stage.requiredFields) ? stage.requiredFields : [],
          sortOrder: Number(stage.sortOrder || 0)
        })),
        lossReasons: (data.lossReasons || []).map(reason => ({
          reasonCode: reason.reasonCode || '',
          reasonName: reason.reasonName || '',
          sortOrder: Number(reason.sortOrder || 0)
        }))
      }
      this.activePipelineCode = this.salesProcessForm.defaultPipelineCode
      this.ensureCurrentPipelineStage()
    },
    // 新增推进中阶段，编码和名称由管理员按企业销售语言填写。
    addStage() {
      this.currentPipeline.stages.push({
        stageCode: '',
        stageName: '',
        stageType: 'open',
        winProbability: 0,
        stayLimitDays: 14,
        requiredFields: [],
        sortOrder: (this.currentPipeline.stages.length + 1) * 10
      })
    },
    // 删除阶段前保留至少一个阶段，避免保存后商机无法选择阶段。
    removeStage(index) {
      if (this.currentPipeline.stages.length <= 1) {
        this.$message.warning('至少保留一个商机阶段')
        return
      }
      this.currentPipeline.stages.splice(index, 1)
    },
    // 新增销售管道，编码初始为空，保存前由管理员填写租户内唯一编码。
    addPipeline() {
      const nextIndex = this.salesProcessForm.pipelines.length + 1
      const pipeline = {
        pipelineCode: `pipeline_${nextIndex}`,
        pipelineName: `销售管道 ${nextIndex}`,
        stages: [
          { stageCode: 'qualified', stageName: '需求确认', stageType: 'open', winProbability: 10, stayLimitDays: 14, requiredFields: [], sortOrder: 10 },
          { stageCode: 'won', stageName: '赢单', stageType: 'won', winProbability: 100, stayLimitDays: 0, requiredFields: [], sortOrder: 20 },
          { stageCode: 'lost', stageName: '输单', stageType: 'lost', winProbability: 0, stayLimitDays: 0, requiredFields: ['lossReason'], sortOrder: 30 }
        ]
      }
      this.salesProcessForm.pipelines.push(pipeline)
      this.activePipelineCode = pipeline.pipelineCode
    },
    // 删除当前销售管道，默认管道和最后一个管道不可删除，避免旧商机无管道承接。
    removePipeline() {
      if (this.currentPipeline.pipelineCode === this.salesProcessForm.defaultPipelineCode) {
        this.$message.warning('默认管道不能删除')
        return
      }
      if (this.salesProcessForm.pipelines.length <= 1) {
        this.$message.warning('至少保留一个销售管道')
        return
      }
      const index = this.salesProcessForm.pipelines.findIndex(item => item.pipelineCode === this.activePipelineCode)
      if (index >= 0) {
        this.salesProcessForm.pipelines.splice(index, 1)
        this.activePipelineCode = this.salesProcessForm.defaultPipelineCode
      }
    },
    // 确保当前管道始终至少有一个阶段，避免阶段表格为空导致保存失败。
    ensureCurrentPipelineStage() {
      if (this.currentPipeline && (!this.currentPipeline.stages || !this.currentPipeline.stages.length)) {
        this.$set(this.currentPipeline, 'stages', [
          { stageCode: 'qualified', stageName: '需求确认', stageType: 'open', winProbability: 10, stayLimitDays: 14, requiredFields: [], sortOrder: 10 }
        ])
      }
    },
    // 新增输单原因，输单原因可为空但有助于老板看板分析。
    addLossReason() {
      this.salesProcessForm.lossReasons.push({
        reasonCode: '',
        reasonName: '',
        sortOrder: (this.salesProcessForm.lossReasons.length + 1) * 10
      })
    },
    // 删除当前行输单原因，已存在商机的历史文本原因不会被前端直接修改。
    removeLossReason(index) {
      this.salesProcessForm.lossReasons.splice(index, 1)
    },
    // 保存销售流程前做基础完整性校验，防止空编码导致后端拒绝或商机阶段不可读。
    async submitSalesProcess() {
      const invalidPipeline = this.salesProcessForm.pipelines.some(pipeline => !pipeline.pipelineCode || !pipeline.pipelineName)
      const invalidStage = this.salesProcessForm.pipelines.some(pipeline =>
        !pipeline.stages || !pipeline.stages.length || pipeline.stages.some(stage => !stage.stageCode || !stage.stageName)
      )
      const invalidReason = this.salesProcessForm.lossReasons.some(reason => !reason.reasonCode || !reason.reasonName)
      if (invalidPipeline) {
        this.$message.error('管道编码和名称不能为空')
        return
      }
      if (invalidStage) {
        this.$message.error('阶段编码和名称不能为空')
        return
      }
      if (invalidReason) {
        this.$message.error('输单原因编码和名称不能为空')
        return
      }
      this.salesProcessSaving = true
      try {
        const payload = Object.assign({}, this.salesProcessForm, {
          pipelineName: this.salesProcessForm.pipelines[0].pipelineName,
          stages: this.salesProcessForm.pipelines[0].stages
        })
        const response = await updateTenantSalesProcess(payload)
        this.applySalesProcess(response.data.data || {})
        this.$message.success('销售流程已保存')
      } finally {
        this.salesProcessSaving = false
      }
    },
    // 格式化订阅时间字段，空值统一显示短横线。
    formatTime(value) {
      if (!value) {
        return '-'
      }
      return String(value).replace('T', ' ')
    },
    // 将订阅状态枚举转换为租户侧可读中文。
    subscriptionStatusText(status) {
      const labels = {
        active: '启用',
        trialing: '试用中',
        pending_formal: '待转正式',
        formal: '正式',
        suspended: '暂停',
        expired: '已到期',
        canceled: '已取消',
        archived: '已归档',
        inactive: '未开通'
      }
      return labels[status] || status || '-'
    },
    // 展示权益值和单位，布尔权益没有额度时只展示开通状态。
    entitlementValueText(item) {
      if (item.value === null || item.value === undefined || item.value === '') {
        return '-'
      }
      return `${item.value}${item.unit || ''}`
    }
  }
}
</script>

<style scoped>
.settings-card {
  border: 1px solid #e5e7eb;
}

.sales-process-card {
  margin-top: 16px;
}

.subscription-card {
  margin-top: 16px;
}

.developer-settings-card {
  margin-top: 16px;
}

.recycle-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.recycle-tip {
  margin: 12px 0 0;
  color: #92400e;
  font-size: 12px;
  line-height: 20px;
}

.developer-settings-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}

.developer-settings-grid div {
  border: 1px solid #e5e7eb;
  border-radius: 6px;
  padding: 12px;
}

.developer-settings-grid strong,
.developer-settings-grid span {
  display: block;
}

.sales-process-head,
.section-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.process-section {
  margin-top: 16px;
}

.subscription-main,
.usage-grid,
.entitlement-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.usage-grid,
.entitlement-grid {
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.subscription-main div,
.usage-grid div,
.entitlement-grid div {
  min-width: 0;
  padding: 12px;
  background: #f8fafc;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
}

.subscription-main span,
.usage-grid span,
.entitlement-grid span {
  display: block;
  color: #64748b;
  font-size: 12px;
  line-height: 18px;
}

.subscription-main strong,
.usage-grid strong,
.entitlement-grid strong {
  display: block;
  margin-top: 6px;
  color: #111827;
  font-size: 14px;
  line-height: 20px;
  word-break: break-word;
}

.subscription-block {
  margin-top: 16px;
}

.section-bar {
  margin-bottom: 10px;
}

.pipeline-editor {
  display: flex;
  align-items: center;
  gap: 8px;
}

.pipeline-select {
  width: 260px;
}

.card-head p {
  margin: 8px 0 0;
  color: #64748b;
}

.full-width {
  width: 100%;
}

@media (max-width: 900px) {
  .subscription-main,
  .usage-grid,
  .entitlement-grid,
  .developer-settings-grid {
    grid-template-columns: 1fr;
  }
}
</style>
