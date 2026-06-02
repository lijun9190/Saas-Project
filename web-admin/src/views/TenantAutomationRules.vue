<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">CRM 自动化</p>
        <h1>自动化规则</h1>
      </div>
      <div class="page-actions">
        <el-button icon="el-icon-refresh" :loading="loading" @click="loadAutomationPage">刷新</el-button>
      </div>
    </div>

    <div class="automation-layout">
      <el-card shadow="never" class="automation-card">
        <div slot="header" class="card-head">
          <strong>常用规则</strong>
          <span>选择模板后可调整 JSON 配置并保存。</span>
        </div>
        <div class="template-list">
          <button
            v-for="template in ruleTemplates"
            :key="template.key"
            type="button"
            class="template-item"
            @click="openRuleDialog(template)"
          >
            <span>{{ template.name }}</span>
            <small>{{ template.summary }}</small>
          </button>
        </div>
      </el-card>

      <el-card shadow="never" class="automation-card wide-card">
        <div slot="header" class="card-head horizontal">
          <div>
            <strong>规则列表</strong>
            <span>启停状态会由后端按当前租户校验。</span>
          </div>
          <el-select v-model="ruleFilters.triggerType" size="small" clearable placeholder="触发类型" @change="loadAutomationRules">
            <el-option label="阶段变化建任务" value="opportunity_stage_changed" />
            <el-option label="长期未跟进提醒" value="customer_inactive" />
            <el-option label="线索自动分配" value="lead_created" />
            <el-option label="客户生命周期变化" value="customer_lifecycle_changed" />
            <el-option label="客户长期未跟进" value="customer_stale" />
            <el-option label="合同即将到期" value="contract_expiring" />
            <el-option label="商机预计成交临近" value="opportunity_close_due" />
            <el-option label="任务逾期" value="task_overdue" />
            <el-option label="客户评分变化" value="customer_score_changed" />
            <el-option label="续约高风险" value="renewal_risk_high" />
          </el-select>
        </div>
        <el-table v-loading="loading" :data="automationRules" size="small" empty-text="暂无自动化规则">
          <el-table-column prop="name" label="规则" min-width="150" />
          <el-table-column label="类型" min-width="130">
            <template slot-scope="{ row }">{{ triggerTypeName(row.triggerType) }}</template>
          </el-table-column>
          <el-table-column prop="actionType" label="动作" min-width="130" />
          <el-table-column prop="priority" label="优先级" width="80" />
          <el-table-column label="启用" width="90">
            <template slot-scope="{ row }">
              <el-switch :value="row.enabled !== false" @change="toggleRuleStatus(row, $event)" />
            </template>
          </el-table-column>
          <el-table-column label="操作" width="150">
            <template slot-scope="{ row }">
              <el-button type="text" size="mini" @click="openRuleDialog(row)">编辑</el-button>
              <el-button type="text" size="mini" @click="previewRule(row)">试运行</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-card>

      <el-card shadow="never" class="automation-card wide-card">
        <div slot="header" class="card-head">
          <strong>最近执行结果</strong>
          <span>查看自动化任务创建、跳过和失败情况。</span>
        </div>
        <el-table :data="automationExecutionLogs" size="small" empty-text="暂无执行结果">
          <el-table-column prop="ruleName" label="规则" min-width="150" />
          <el-table-column label="状态" width="90">
            <template slot-scope="{ row }">
              <el-tag size="mini" :type="executionStatusTagType(row.status)">
                {{ executionStatusName(row.status) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="actionType" label="动作" min-width="130" />
          <el-table-column label="对象" min-width="130">
            <template slot-scope="{ row }">{{ row.objectType || '-' }}:{{ row.objectId || '-' }}</template>
          </el-table-column>
          <el-table-column prop="createdCount" label="创建" width="80" />
          <el-table-column prop="skippedCount" label="跳过" width="80" />
          <el-table-column prop="detail" label="说明" min-width="180" />
          <el-table-column prop="executedAt" label="执行时间" min-width="150" />
        </el-table>
      </el-card>
    </div>

    <el-dialog :title="ruleDialog.title" :visible.sync="ruleDialog.visible" width="720px">
      <el-form label-width="110px" size="small">
        <el-form-item label="规则名称">
          <el-input v-model="ruleDialog.form.name" />
        </el-form-item>
        <el-form-item label="触发类型">
          <el-select v-model="ruleDialog.form.triggerType">
            <el-option label="阶段变化建任务" value="opportunity_stage_changed" />
            <el-option label="长期未跟进提醒" value="customer_inactive" />
            <el-option label="线索自动分配" value="lead_created" />
            <el-option label="客户生命周期变化" value="customer_lifecycle_changed" />
            <el-option label="客户长期未跟进" value="customer_stale" />
            <el-option label="合同即将到期" value="contract_expiring" />
            <el-option label="商机预计成交临近" value="opportunity_close_due" />
            <el-option label="任务逾期" value="task_overdue" />
            <el-option label="客户评分变化" value="customer_score_changed" />
            <el-option label="续约高风险" value="renewal_risk_high" />
          </el-select>
        </el-form-item>
        <el-form-item label="动作类型">
          <el-select v-model="ruleDialog.form.actionType">
            <el-option label="创建跟进任务" value="create_follow_task" />
            <el-option label="分配线索" value="assign_lead" />
            <el-option label="创建站内通知" value="create_notification" />
            <el-option label="打标签" value="tag_object" />
            <el-option label="改生命周期" value="change_customer_lifecycle" />
            <el-option label="分配负责人" value="assign_owner" />
            <el-option label="创建续约商机" value="create_renewal_opportunity" />
          </el-select>
        </el-form-item>
        <el-form-item label="条件构建器">
          <div class="condition-builder">
            <el-input v-model="ruleDialog.form.conditionDraft.priority" placeholder="客户优先级" />
            <el-input v-model="ruleDialog.form.conditionDraft.lifecycle" placeholder="生命周期" />
            <el-input v-model="ruleDialog.form.conditionDraft.source" placeholder="来源" />
            <el-input v-model="ruleDialog.form.conditionDraft.tags" placeholder="标签，逗号分隔" />
            <el-input v-model="ruleDialog.form.conditionDraft.ownerUserId" placeholder="负责人ID" />
            <el-input v-model="ruleDialog.form.conditionDraft.amountGte" placeholder="金额区间下限" />
            <el-input v-model="ruleDialog.form.conditionDraft.amountLte" placeholder="金额区间上限" />
            <el-input v-model="ruleDialog.form.conditionDraft.stage" placeholder="阶段" />
            <el-input v-model="ruleDialog.form.conditionDraft.unfollowedDaysGte" placeholder="未跟进天数" />
            <el-button size="mini" @click="buildConditionConfig">生成条件</el-button>
          </div>
        </el-form-item>
        <el-form-item label="触发配置">
          <el-input v-model="ruleDialog.form.triggerConfigText" type="textarea" :rows="3" />
        </el-form-item>
        <el-form-item label="条件配置">
          <el-input v-model="ruleDialog.form.conditionConfigText" type="textarea" :rows="3" />
        </el-form-item>
        <el-form-item label="动作配置">
          <el-input v-model="ruleDialog.form.actionConfigText" type="textarea" :rows="4" />
        </el-form-item>
        <el-form-item label="优先级">
          <el-input-number v-model="ruleDialog.form.priority" :min="0" :max="999" />
        </el-form-item>
        <el-form-item label="重复保护键">
          <el-input v-model="ruleDialog.form.repeatProtectKey" />
        </el-form-item>
        <el-form-item label="重复保护窗口">
          <el-input v-model="ruleDialog.form.repeatProtectMinutes" placeholder="分钟，写入动作配置 repeatProtectMinutes" />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="ruleDialog.form.enabled" />
        </el-form-item>
        <el-form-item v-if="ruleDialog.previewResult" label="试运行结果">
          <div class="preview-result">
            <span>预计命中 {{ ruleDialog.previewResult.matchedObjectCount || 0 }}</span>
            <span>预计动作 {{ ruleDialog.previewResult.estimatedActionCount || 0 }}</span>
            <span>跳过 {{ ruleDialog.previewResult.skippedObjectCount || 0 }}</span>
          </div>
        </el-form-item>
      </el-form>
      <div slot="footer">
        <el-button @click="ruleDialog.visible = false">取消</el-button>
        <el-button :loading="ruleDialog.previewing" @click="previewDraftRule">试运行</el-button>
        <el-button type="primary" :loading="ruleDialog.saving" @click="submitRule">保存</el-button>
      </div>
    </el-dialog>
  </section>
</template>

<script>
import {
  createTenantAutomationRule,
  fetchTenantAutomationExecutionLogs,
  fetchTenantAutomationRules,
  previewTenantAutomationDraftRule,
  previewTenantAutomationRule,
  updateTenantAutomationRuleStatus
} from '../api/tenant'

export default {
  name: 'TenantAutomationRules',
  data() {
    return {
      loading: false,
      automationRules: [],
      automationExecutionLogs: [],
      ruleFilters: {
        triggerType: ''
      },
      ruleTemplates: [
        {
          key: 'stage-task',
          name: '阶段变化建任务',
          summary: '商机进入指定阶段后创建跟进任务',
          nameValue: '报价阶段自动回访',
          triggerType: 'opportunity_stage_changed',
          actionType: 'create_follow_task',
          triggerConfigText: '{ "stageCode": "proposal" }',
          conditionConfigText: '{}',
          actionConfigText: '{ "title": "提交报价后回访", "content": "确认客户反馈", "dueDays": 2 }',
          repeatProtectKey: 'opportunity_stage_task'
        },
        {
          key: 'stale-customer',
          name: '长期未跟进提醒',
          summary: '客户超过阈值未跟进时生成提醒',
          nameValue: '15天未跟进客户提醒',
          triggerType: 'customer_inactive',
          actionType: 'create_follow_task',
          triggerConfigText: '{}',
          conditionConfigText: '{ "unfollowedDaysGte": 15 }',
          actionConfigText: '{ "title": "唤醒沉默客户", "content": "确认客户近况", "dueDays": 1 }',
          repeatProtectKey: 'stale_customer_15d'
        },
        {
          key: 'lead-assign',
          name: '线索自动分配',
          summary: '新线索进入后按负载自动分配',
          nameValue: '新线索按负载分配',
          triggerType: 'lead_created',
          actionType: 'assign_lead',
          triggerConfigText: '{}',
          conditionConfigText: '{}',
          actionConfigText: '{ "strategy": "load" }',
          repeatProtectKey: 'lead_assign_load'
        },
        {
          key: 'renewal-risk-notice',
          name: '续约高风险提醒',
          summary: '客户进入续约高风险后创建站内通知',
          nameValue: '续约高风险客户提醒',
          triggerType: 'renewal_risk_high',
          actionType: 'create_notification',
          triggerConfigText: '{}',
          conditionConfigText: '{ "riskLevel": "high" }',
          actionConfigText: '{ "title": "续约高风险提醒", "content": "请及时处理续约风险客户" }',
          repeatProtectKey: 'renewal_risk_high_notice'
        }
      ],
      ruleDialog: {
        visible: false,
        title: '新增自动化规则',
        saving: false,
        previewing: false,
        previewResult: null,
        form: this.emptyRuleForm()
      }
    }
  },
  created() {
    this.loadAutomationPage()
  },
  methods: {
    // 加载规则和最近执行记录，页面只展示当前租户范围内的数据。
    async loadAutomationPage() {
      this.loading = true
      try {
        await Promise.all([this.loadAutomationRules(), this.loadExecutionLogs()])
      } finally {
        this.loading = false
      }
    },
    // 查询自动化规则列表，筛选条件只用于当前租户内过滤。
    async loadAutomationRules() {
      const response = await fetchTenantAutomationRules({
        triggerType: this.ruleFilters.triggerType || undefined
      })
      this.automationRules = response.data.data || []
    },
    // 查询最近执行结果，帮助管理员确认规则运行状态。
    async loadExecutionLogs() {
      const response = await fetchTenantAutomationExecutionLogs()
      this.automationExecutionLogs = response.data.data || []
    },
    // 打开新增或编辑弹窗，模板和已有规则都归一成同一表单结构。
    openRuleDialog(rule) {
      const isTemplate = Boolean(rule && rule.key)
      this.ruleDialog.title = isTemplate ? rule.name : '编辑自动化规则'
      this.ruleDialog.form = {
        id: isTemplate ? null : rule.id,
        name: isTemplate ? rule.nameValue : rule.name,
        triggerType: rule.triggerType,
        actionType: rule.actionType,
        triggerConfigText: isTemplate ? rule.triggerConfigText : (rule.triggerConfig || '{}'),
        conditionConfigText: isTemplate ? rule.conditionConfigText : (rule.conditionConfig || '{}'),
        actionConfigText: isTemplate ? rule.actionConfigText : (rule.actionConfig || '{}'),
        conditionDraft: this.emptyConditionDraft(),
        enabled: isTemplate ? true : rule.enabled !== false,
        priority: isTemplate ? 100 : (rule.priority || 100),
        repeatProtectKey: isTemplate ? rule.repeatProtectKey : (rule.repeatProtectKey || ''),
        repeatProtectMinutes: ''
      }
      this.ruleDialog.previewResult = null
      this.ruleDialog.visible = true
    },
    // 将表单条件构建器输出为后端白名单 JSON，避免管理员手写任意字段。
    buildConditionConfig() {
      const draft = this.ruleDialog.form.conditionDraft || {}
      const condition = {}
      ;['priority', 'lifecycle', 'source', 'ownerUserId', 'amountGte', 'amountLte', 'stage', 'unfollowedDaysGte'].forEach((key) => {
        if (draft[key]) {
          condition[key] = draft[key]
        }
      })
      if (draft.tags) {
        condition.tags = String(draft.tags).split(',').map(item => item.trim()).filter(Boolean)
      }
      this.ruleDialog.form.conditionConfigText = JSON.stringify(condition)
    },
    // 保存自动化规则，JSON 文本由后端最终校验，前端保持原样提交。
    async submitRule() {
      this.ruleDialog.saving = true
      try {
        const form = this.ruleDialog.form
        await createTenantAutomationRule({
          name: form.name,
          triggerType: form.triggerType,
          triggerConfig: form.triggerConfigText,
          conditionConfig: form.conditionConfigText,
          actionType: form.actionType,
          actionConfig: this.actionConfigWithRepeatWindow(form),
          enabled: form.enabled,
          priority: form.priority,
          repeatProtectKey: form.repeatProtectKey
        })
        this.ruleDialog.visible = false
        this.$message.success('自动化规则已保存')
        await this.loadAutomationPage()
      } finally {
        this.ruleDialog.saving = false
      }
    },
    // 保存前试运行规则草稿，只展示影响预估，不创建任务或通知。
    async previewDraftRule() {
      this.ruleDialog.previewing = true
      try {
        const form = this.ruleDialog.form
        const response = await previewTenantAutomationDraftRule({
          name: form.name || '未命名规则',
          triggerType: form.triggerType,
          triggerConfig: form.triggerConfigText,
          conditionConfig: form.conditionConfigText,
          actionType: form.actionType,
          actionConfig: this.actionConfigWithRepeatWindow(form),
          priority: form.priority,
          repeatProtectKey: form.repeatProtectKey,
          matchedObjectCount: 0,
          skippedObjectCount: 0,
          skipReasons: []
        })
        this.ruleDialog.previewResult = response.data.data || {}
      } finally {
        this.ruleDialog.previewing = false
      }
    },
    // 启停当前租户规则，后端负责校验规则归属。
    async toggleRuleStatus(row, enabled) {
      await updateTenantAutomationRuleStatus(row.id, { enabled })
      this.$message.success(enabled ? '规则已启用' : '规则已停用')
      await this.loadAutomationRules()
    },
    // 试运行当前规则，返回结果用于确认影响范围。
    async previewRule(row) {
      const response = await previewTenantAutomationRule(row.id)
      const result = response.data.data || {}
      this.$message.success(`预计影响 ${result.affectedCustomerCount || result.taskCount || 0} 条数据`)
      await this.loadExecutionLogs()
    },
    triggerTypeName(triggerType) {
      if (triggerType === 'opportunity_stage_changed') {
        return '阶段变化建任务'
      }
      if (triggerType === 'customer_inactive') {
        return '长期未跟进提醒'
      }
      if (triggerType === 'lead_created') {
        return '线索自动分配'
      }
      const labels = {
        customer_lifecycle_changed: '客户生命周期变化',
        customer_stale: '客户长期未跟进',
        contract_expiring: '合同即将到期',
        opportunity_close_due: '商机预计成交临近',
        task_overdue: '任务逾期',
        customer_score_changed: '客户评分变化',
        renewal_risk_high: '续约高风险'
      }
      if (labels[triggerType]) {
        return labels[triggerType]
      }
      return triggerType || '-'
    },
    executionStatusName(status) {
      const labels = {
        success: '成功',
        skipped: '跳过',
        failed: '失败'
      }
      return labels[status] || status || '-'
    },
    executionStatusTagType(status) {
      const types = {
        success: 'success',
        skipped: 'info',
        failed: 'danger'
      }
      return types[status] || 'info'
    },
    // 合并重复保护窗口到动作配置，后端按规则、对象和接收人控制频率。
    actionConfigWithRepeatWindow(form) {
      if (!form.repeatProtectMinutes) {
        return form.actionConfigText
      }
      const config = JSON.parse(form.actionConfigText || '{}')
      config.repeatProtectMinutes = Number(form.repeatProtectMinutes)
      return JSON.stringify(config)
    },
    emptyRuleForm() {
      return {
        id: null,
        name: '',
        triggerType: 'opportunity_stage_changed',
        actionType: 'create_follow_task',
        triggerConfigText: '{}',
        conditionConfigText: '{}',
        conditionDraft: this.emptyConditionDraft(),
        actionConfigText: '{}',
        enabled: true,
        priority: 100,
        repeatProtectKey: '',
        repeatProtectMinutes: ''
      }
    },
    emptyConditionDraft() {
      return {
        priority: '',
        lifecycle: '',
        source: '',
        tags: '',
        ownerUserId: '',
        amountGte: '',
        amountLte: '',
        stage: '',
        unfollowedDaysGte: ''
      }
    }
  }
}
</script>

<style scoped>
.automation-layout {
  display: grid;
  grid-template-columns: 280px minmax(0, 1fr);
  gap: 18px;
}

.automation-card {
  border: 1px solid #e5e7eb;
}

.wide-card {
  grid-column: span 1;
}

.card-head {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.card-head.horizontal {
  flex-direction: row;
  align-items: center;
  justify-content: space-between;
}

.card-head span {
  color: #64748b;
  font-size: 13px;
}

.template-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.template-item {
  display: flex;
  flex-direction: column;
  gap: 5px;
  width: 100%;
  padding: 12px;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
  background: #ffffff;
  color: #0f172a;
  text-align: left;
  cursor: pointer;
}

.template-item:hover {
  border-color: #2563eb;
}

.template-item small {
  color: #64748b;
  line-height: 1.4;
}

.condition-builder {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
}

.preview-result {
  display: flex;
  gap: 12px;
  color: #475569;
}

@media (max-width: 900px) {
  .automation-layout {
    grid-template-columns: 1fr;
  }
}
</style>
