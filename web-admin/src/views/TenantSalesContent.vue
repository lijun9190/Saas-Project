<template>
  <section class="sales-content-page">
    <header class="page-heading">
      <div>
        <p class="eyebrow">销售运营</p>
        <h1>销售内容与 Playbook</h1>
        <p>统一维护站内话术、报价说明、续约模板、工单模板和关键流程检查项。</p>
      </div>
      <div class="heading-note">
        <strong>人工维护</strong>
        <span>第一版不使用 AI 生成，不接外部知识库或消息触达。</span>
      </div>
    </header>

    <div class="metric-strip">
      <div>
        <span>内容使用</span>
        <strong>{{ metrics.totalUsageCount || 0 }}</strong>
      </div>
      <div>
        <span>查看</span>
        <strong>{{ actionCount('view') }}</strong>
      </div>
      <div>
        <span>应用</span>
        <strong>{{ actionCount('apply') }}</strong>
      </div>
      <div>
        <span>检查项完成</span>
        <strong>{{ actionCount('complete') }}</strong>
      </div>
    </div>

    <div class="workspace">
      <main class="primary-workspace">
        <el-tabs v-model="activeTab" @tab-click="loadActiveTab">
          <el-tab-pane label="内容库" name="content">
            <div class="toolbar">
              <el-select v-model="contentFilter" clearable size="small" placeholder="全部内容类型" @change="loadContents">
                <el-option v-for="item in contentTypes" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
              <el-button type="primary" size="small" icon="el-icon-plus" @click="openContentDialog()">新增内容</el-button>
            </div>
            <el-table :data="contents" v-loading="loading" size="small" empty-text="暂无销售内容">
              <el-table-column prop="title" label="标题" min-width="180">
                <template slot-scope="{ row }">
                  <div class="title-cell">
                    <strong>{{ row.title }}</strong>
                    <span>{{ contentTypeLabel(row.contentType) }} · V{{ row.versionNo || 1 }}</span>
                  </div>
                </template>
              </el-table-column>
              <el-table-column label="适用条件" min-width="230">
                <template slot-scope="{ row }">
                  <span>{{ conditionSummary(row) }}</span>
                </template>
              </el-table-column>
              <el-table-column label="状态" width="90">
                <template slot-scope="{ row }">
                  <el-tag size="mini" :type="row.enabled ? 'success' : 'info'">{{ row.enabled ? '启用' : '停用' }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="150" fixed="right">
                <template slot-scope="{ row }">
                  <el-button type="text" size="mini" @click="openContentDialog(row)">编辑</el-button>
                  <el-button type="text" size="mini" @click="toggleContent(row)">{{ row.enabled ? '停用' : '启用' }}</el-button>
                </template>
              </el-table-column>
            </el-table>
          </el-tab-pane>

          <el-tab-pane label="检查清单" name="checklist">
            <div class="toolbar">
              <el-select v-model="sceneFilter" clearable size="small" placeholder="全部业务场景" @change="loadChecklists">
                <el-option v-for="item in sceneTypes" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
              <el-button type="primary" size="small" icon="el-icon-plus" @click="openChecklistDialog()">新增检查项</el-button>
            </div>
            <el-table :data="checklists" v-loading="loading" size="small" empty-text="暂无检查项">
              <el-table-column prop="title" label="检查项" min-width="190">
                <template slot-scope="{ row }">
                  <div class="title-cell">
                    <strong>{{ row.title }}</strong>
                    <span>{{ sceneTypeLabel(row.sceneType) }} · V{{ row.versionNo || 1 }}</span>
                  </div>
                </template>
              </el-table-column>
              <el-table-column prop="description" label="业务说明" min-width="220" show-overflow-tooltip />
              <el-table-column label="要求" width="130">
                <template slot-scope="{ row }">
                  {{ row.requiredFlag ? '必填' : '建议' }} · {{ row.dueDays || 0 }} 天
                </template>
              </el-table-column>
              <el-table-column label="状态" width="90">
                <template slot-scope="{ row }">
                  <el-tag size="mini" :type="row.enabled ? 'success' : 'info'">{{ row.enabled ? '启用' : '停用' }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="150" fixed="right">
                <template slot-scope="{ row }">
                  <el-button type="text" size="mini" @click="openChecklistDialog(row)">编辑</el-button>
                  <el-button type="text" size="mini" @click="toggleChecklist(row)">{{ row.enabled ? '停用' : '启用' }}</el-button>
                </template>
              </el-table-column>
            </el-table>
          </el-tab-pane>
        </el-tabs>
      </main>

      <aside class="context-inspector">
        <div class="inspector-heading">
          <div>
            <p class="eyebrow">对象上下文</p>
            <h2>推荐与执行</h2>
          </div>
          <el-button type="text" icon="el-icon-refresh" @click="loadContext">刷新</el-button>
        </div>

        <el-form label-position="top" size="small">
          <div class="context-fields">
            <el-form-item label="对象类型">
              <el-select v-model="context.objectType" @change="resetContextResults">
                <el-option v-for="item in objectTypes" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
            <el-form-item label="对象编号">
              <el-input v-model.trim="context.objectId" placeholder="输入当前可读对象 ID" />
            </el-form-item>
          </div>
          <el-form-item label="Playbook 场景">
            <el-select v-model="context.sceneType">
              <el-option v-for="item in sceneTypes" :key="item.value" :label="item.label" :value="item.value" />
            </el-select>
          </el-form-item>
          <div class="context-actions">
            <el-button type="primary" size="small" :loading="contextLoading" @click="loadContext">获取推荐</el-button>
            <el-button size="small" :disabled="!validContext" @click="materializeChecklist">生成检查清单</el-button>
          </div>
          <div class="result-recorder">
            <el-select v-model="context.objectResult" placeholder="记录对象结果">
              <el-option label="推进成功" value="advanced" />
              <el-option label="报价通过" value="quote_approved" />
              <el-option label="续约完成" value="renewed" />
              <el-option label="工单关闭" value="ticket_closed" />
              <el-option label="未达成" value="not_achieved" />
            </el-select>
            <el-button size="small" :disabled="!validContext || !context.objectResult" @click="recordObjectResult">记录结果</el-button>
          </div>
        </el-form>

        <section class="inspector-section">
          <h3>推荐内容</h3>
          <div v-if="recommendations.length" class="recommendation-list">
            <article v-for="item in recommendations" :key="item.id">
              <div>
                <el-tag size="mini">{{ contentTypeLabel(item.contentType) }}</el-tag>
                <span>{{ item.recommendationReason || '通用内容' }}</span>
              </div>
              <h4>{{ item.title }}</h4>
              <p>{{ item.contentBody }}</p>
              <footer>
                <el-button type="text" size="mini" @click="copyContent(item)">复制</el-button>
                <el-button type="text" size="mini" @click="applyContent(item)">标记应用</el-button>
              </footer>
            </article>
          </div>
          <el-empty v-else description="输入对象后获取推荐" :image-size="64" />
        </section>

        <section class="inspector-section">
          <h3>执行检查项</h3>
          <div v-if="executions.length" class="execution-list">
            <article v-for="item in executions" :key="item.executionId">
              <div class="execution-title">
                <strong>{{ item.title }}</strong>
                <el-tag size="mini" :type="executionTag(item.executionStatus)">{{ executionLabel(item.executionStatus) }}</el-tag>
              </div>
              <p>{{ item.description || item.recommendationReason }}</p>
              <div v-if="item.executionStatus === 'pending'" class="execution-actions">
                <el-button type="text" size="mini" @click="completeExecution(item)">完成</el-button>
                <el-button type="text" size="mini" @click="skipExecution(item)">跳过</el-button>
              </div>
            </article>
          </div>
          <el-empty v-else description="尚未生成检查清单" :image-size="64" />
        </section>
      </aside>
    </div>

    <el-dialog :title="contentForm.id ? '编辑销售内容' : '新增销售内容'" :visible.sync="contentDialogVisible"
               width="620px" custom-class="sales-content-dialog">
      <el-form label-position="top" size="small">
        <div class="form-grid">
          <el-form-item label="内容编码">
            <el-input v-model.trim="contentForm.contentCode" :disabled="Boolean(contentForm.id)" placeholder="例如 quote_standard" />
          </el-form-item>
          <el-form-item label="内容类型">
            <el-select v-model="contentForm.contentType">
              <el-option v-for="item in contentTypes" :key="item.value" :label="item.label" :value="item.value" />
            </el-select>
          </el-form-item>
        </div>
        <el-form-item label="标题"><el-input v-model.trim="contentForm.title" maxlength="128" /></el-form-item>
        <el-form-item label="正文">
          <el-input v-model="contentForm.contentBody" type="textarea" :rows="6" maxlength="5000" show-word-limit />
        </el-form-item>
        <div class="form-grid">
          <el-form-item label="适用行业"><el-input v-model.trim="contentForm.applicableIndustries" placeholder="多个编码用逗号分隔" /></el-form-item>
          <el-form-item label="适用阶段"><el-input v-model.trim="contentForm.applicableStages" placeholder="例如 proposal,negotiation" /></el-form-item>
          <el-form-item label="客户类型"><el-input v-model.trim="contentForm.applicableCustomerTypes" placeholder="例如 key,standard" /></el-form-item>
          <el-form-item label="可见角色"><el-input v-model.trim="contentForm.visibleRoles" placeholder="例如 member,admin" /></el-form-item>
        </div>
      </el-form>
      <span slot="footer">
        <el-button size="small" @click="contentDialogVisible = false">取消</el-button>
        <el-button type="primary" size="small" :loading="saving" @click="submitContent">保存</el-button>
      </span>
    </el-dialog>

    <el-dialog :title="checklistForm.id ? '编辑检查项' : '新增检查项'" :visible.sync="checklistDialogVisible"
               width="620px" custom-class="sales-content-dialog">
      <el-form label-position="top" size="small">
        <div class="form-grid">
          <el-form-item label="检查项编码">
            <el-input v-model.trim="checklistForm.checklistCode" :disabled="Boolean(checklistForm.id)" />
          </el-form-item>
          <el-form-item label="业务场景">
            <el-select v-model="checklistForm.sceneType">
              <el-option v-for="item in sceneTypes" :key="item.value" :label="item.label" :value="item.value" />
            </el-select>
          </el-form-item>
        </div>
        <el-form-item label="检查项标题"><el-input v-model.trim="checklistForm.title" maxlength="128" /></el-form-item>
        <el-form-item label="业务说明"><el-input v-model="checklistForm.description" type="textarea" :rows="3" maxlength="1000" /></el-form-item>
        <div class="form-grid">
          <el-form-item label="适用阶段"><el-input v-model.trim="checklistForm.applicableStages" /></el-form-item>
          <el-form-item label="适用角色"><el-input v-model.trim="checklistForm.applicableRoles" /></el-form-item>
          <el-form-item label="截止天数"><el-input-number v-model="checklistForm.dueDays" :min="0" :max="365" /></el-form-item>
          <el-form-item label="检查要求"><el-switch v-model="checklistForm.requiredFlag" active-text="必填" inactive-text="建议" /></el-form-item>
        </div>
      </el-form>
      <span slot="footer">
        <el-button size="small" @click="checklistDialogVisible = false">取消</el-button>
        <el-button type="primary" size="small" :loading="saving" @click="submitChecklist">保存</el-button>
      </span>
    </el-dialog>
  </section>
</template>

<script>
import {
  fetchTenantSalesContent,
  saveTenantSalesContent,
  updateTenantSalesContentStatus,
  fetchTenantPlaybookChecklists,
  saveTenantPlaybookChecklist,
  updateTenantPlaybookChecklistStatus,
  fetchTenantSalesContentRecommendations,
  recordTenantSalesContentUsage,
  materializeTenantPlaybook,
  fetchTenantPlaybookExecutions,
  updateTenantPlaybookExecution,
  recordTenantSalesContentObjectResult,
  fetchTenantSalesContentMetrics
} from '../api/tenant'

const emptyContentForm = () => ({
  id: null,
  contentCode: '',
  contentType: 'talk',
  title: '',
  contentBody: '',
  applicableIndustries: '',
  applicableStages: '',
  applicableCustomerTypes: '',
  visibleRoles: '',
  sortOrder: 0
})

const emptyChecklistForm = () => ({
  id: null,
  checklistCode: '',
  sceneType: 'stage',
  title: '',
  description: '',
  applicableStages: '',
  applicableRoles: '',
  requiredFlag: false,
  dueDays: 0,
  sortOrder: 0
})

// 销售内容管理页面，统一维护人工模板并按有权读取的 CRM 对象执行推荐和 Playbook。
export default {
  name: 'TenantSalesContent',
  data() {
    return {
      activeTab: 'content',
      loading: false,
      saving: false,
      contextLoading: false,
      contentFilter: '',
      sceneFilter: '',
      contents: [],
      checklists: [],
      recommendations: [],
      executions: [],
      metrics: {},
      contentDialogVisible: false,
      checklistDialogVisible: false,
      contentForm: emptyContentForm(),
      checklistForm: emptyChecklistForm(),
      context: { objectType: 'opportunity', objectId: '', sceneType: 'stage', objectResult: '' },
      contentTypes: [
        { value: 'talk', label: '销售话术' },
        { value: 'quote', label: '报价说明' },
        { value: 'renewal', label: '续约模板' },
        { value: 'ticket', label: '工单模板' }
      ],
      sceneTypes: [
        { value: 'stage', label: '阶段推进' },
        { value: 'quote', label: '报价确认' },
        { value: 'renewal', label: '续约处理' },
        { value: 'ticket', label: '工单关闭' }
      ],
      objectTypes: [
        { value: 'lead', label: '线索' },
        { value: 'customer', label: '客户' },
        { value: 'opportunity', label: '商机' },
        { value: 'quote', label: '报价' },
        { value: 'contract', label: '合同' },
        { value: 'renewal', label: '续约' },
        { value: 'ticket', label: '工单' }
      ]
    }
  },
  computed: {
    validContext() {
      return Boolean(this.context.objectType && /^\d+$/.test(String(this.context.objectId || '')))
    }
  },
  created() {
    this.loadContents()
    this.loadMetrics()
  },
  methods: {
    // 根据当前页签刷新内容或检查项列表。
    loadActiveTab() {
      if (this.activeTab === 'content') {
        this.loadContents()
      } else {
        this.loadChecklists()
      }
    },
    // 加载销售内容管理列表。
    async loadContents() {
      this.loading = true
      try {
        const response = await fetchTenantSalesContent({ contentType: this.contentFilter || undefined })
        this.contents = response.data.data || []
      } catch (error) {
        this.$message.error('销售内容加载失败')
      } finally {
        this.loading = false
      }
    },
    // 加载 Playbook 检查项管理列表。
    async loadChecklists() {
      this.loading = true
      try {
        const response = await fetchTenantPlaybookChecklists({ sceneType: this.sceneFilter || undefined })
        this.checklists = response.data.data || []
      } catch (error) {
        this.$message.error('检查清单加载失败')
      } finally {
        this.loading = false
      }
    },
    // 加载内容使用和检查项完成指标。
    async loadMetrics() {
      try {
        const response = await fetchTenantSalesContentMetrics()
        this.metrics = response.data.data || {}
      } catch (error) {
        this.metrics = {}
      }
    },
    // 打开内容编辑弹窗并把数组条件转换为逗号文本。
    openContentDialog(row) {
      this.contentForm = row ? {
        ...row,
        applicableIndustries: (row.applicableIndustries || []).join(','),
        applicableStages: (row.applicableStages || []).join(','),
        applicableCustomerTypes: (row.applicableCustomerTypes || []).join(','),
        visibleRoles: (row.visibleRoles || []).join(',')
      } : emptyContentForm()
      this.contentDialogVisible = true
    },
    // 保存人工维护的销售内容，敏感文本由后端再次拦截。
    async submitContent() {
      if (!this.contentForm.contentCode || !this.contentForm.title || !this.contentForm.contentBody) {
        this.$message.warning('请填写内容编码、标题和正文')
        return
      }
      this.saving = true
      try {
        await saveTenantSalesContent(this.contentForm)
        this.$message.success('销售内容已保存')
        this.contentDialogVisible = false
        await this.loadContents()
      } catch (error) {
        this.$message.error(error.response && error.response.data && error.response.data.message
          ? error.response.data.message : '销售内容保存失败')
      } finally {
        this.saving = false
      }
    },
    // 启停内容后立即刷新推荐来源。
    async toggleContent(row) {
      await updateTenantSalesContentStatus(row.id, !row.enabled)
      this.$message.success(row.enabled ? '销售内容已停用' : '销售内容已启用')
      await this.loadContents()
    },
    // 打开检查项编辑弹窗。
    openChecklistDialog(row) {
      this.checklistForm = row ? {
        ...row,
        applicableStages: (row.applicableStages || []).join(','),
        applicableRoles: (row.applicableRoles || []).join(',')
      } : emptyChecklistForm()
      this.checklistDialogVisible = true
    },
    // 保存检查项定义。
    async submitChecklist() {
      if (!this.checklistForm.checklistCode || !this.checklistForm.title) {
        this.$message.warning('请填写检查项编码和标题')
        return
      }
      this.saving = true
      try {
        await saveTenantPlaybookChecklist(this.checklistForm)
        this.$message.success('检查项已保存')
        this.checklistDialogVisible = false
        await this.loadChecklists()
      } catch (error) {
        this.$message.error('检查项保存失败')
      } finally {
        this.saving = false
      }
    },
    // 启停检查项且保留历史执行记录。
    async toggleChecklist(row) {
      await updateTenantPlaybookChecklistStatus(row.id, !row.enabled)
      this.$message.success(row.enabled ? '检查项已停用' : '检查项已启用')
      await this.loadChecklists()
    },
    // 同时读取对象内容推荐和已有 Playbook 状态。
    async loadContext() {
      if (!this.validContext) {
        this.$message.warning('请输入有效对象编号')
        return
      }
      this.contextLoading = true
      try {
        const params = { objectType: this.context.objectType, objectId: Number(this.context.objectId) }
        const [recommendationResponse, executionResponse] = await Promise.all([
          fetchTenantSalesContentRecommendations(params),
          fetchTenantPlaybookExecutions(params)
        ])
        this.recommendations = recommendationResponse.data.data || []
        this.executions = executionResponse.data.data || []
      } catch (error) {
        this.recommendations = []
        this.executions = []
        this.$message.error('对象不存在或当前角色无权读取')
      } finally {
        this.contextLoading = false
      }
    },
    // 按当前业务场景生成检查项执行记录，服务端负责幂等。
    async materializeChecklist() {
      const response = await materializeTenantPlaybook({
        objectType: this.context.objectType,
        objectId: Number(this.context.objectId),
        sceneType: this.context.sceneType
      })
      this.executions = response.data.data || []
      this.$message.success('检查清单已生成')
    },
    // 复制正文并记录复制动作，剪贴板失败时不伪造成功记录。
    async copyContent(item) {
      try {
        await navigator.clipboard.writeText(item.contentBody || '')
        await recordTenantSalesContentUsage(item.id, this.usagePayload('copy'))
        this.$message.success('内容已复制')
        this.loadMetrics()
      } catch (error) {
        this.$message.error('浏览器未允许复制')
      }
    },
    // 标记内容已应用到当前对象。
    async applyContent(item) {
      await recordTenantSalesContentUsage(item.id, this.usagePayload('apply'))
      this.$message.success('已记录应用')
      this.loadMetrics()
    },
    // 记录对象最终结果，后续指标可关联内容使用与业务结果。
    async recordObjectResult() {
      await recordTenantSalesContentObjectResult({
        objectType: this.context.objectType,
        objectId: Number(this.context.objectId),
        objectResult: this.context.objectResult
      })
      this.$message.success('对象结果已记录')
      this.context.objectResult = ''
      this.loadMetrics()
    },
    // 完成检查项并刷新指标。
    async completeExecution(item) {
      await updateTenantPlaybookExecution(item.executionId, { status: 'completed' })
      await this.loadContext()
      this.loadMetrics()
    },
    // 收集跳过原因后提交，避免无理由跳过关键检查。
    async skipExecution(item) {
      try {
        const result = await this.$prompt('请说明跳过原因', '跳过检查项', {
          confirmButtonText: '确认跳过',
          cancelButtonText: '取消',
          inputValidator: value => Boolean(value && value.trim()),
          inputErrorMessage: '跳过原因不能为空'
        })
        await updateTenantPlaybookExecution(item.executionId, {
          status: 'skipped',
          skipReason: result.value
        })
        await this.loadContext()
        this.loadMetrics()
      } catch (error) {
        // 用户取消输入时保持当前执行状态。
      }
    },
    // 对象切换后清理旧推荐，避免误把其他对象内容继续应用。
    resetContextResults() {
      this.recommendations = []
      this.executions = []
    },
    usagePayload(actionType) {
      return {
        objectType: this.context.objectType,
        objectId: Number(this.context.objectId),
        actionType
      }
    },
    actionCount(action) {
      return (this.metrics.actionCounts && this.metrics.actionCounts[action]) || 0
    },
    contentTypeLabel(value) {
      const item = this.contentTypes.find(option => option.value === value)
      return item ? item.label : value
    },
    sceneTypeLabel(value) {
      const item = this.sceneTypes.find(option => option.value === value)
      return item ? item.label : value
    },
    conditionSummary(row) {
      const values = []
      if ((row.applicableIndustries || []).length) values.push(`行业 ${row.applicableIndustries.join('/')}`)
      if ((row.applicableStages || []).length) values.push(`阶段 ${row.applicableStages.join('/')}`)
      if ((row.applicableCustomerTypes || []).length) values.push(`客户 ${row.applicableCustomerTypes.join('/')}`)
      if ((row.visibleRoles || []).length) values.push(`角色 ${row.visibleRoles.join('/')}`)
      return values.length ? values.join(' · ') : '全部对象与角色'
    },
    executionLabel(status) {
      return { pending: '待完成', completed: '已完成', skipped: '已跳过' }[status] || status
    },
    executionTag(status) {
      return { pending: 'warning', completed: 'success', skipped: 'info' }[status] || ''
    }
  }
}
</script>

<style scoped>
.sales-content-page {
  padding: 22px;
  color: #172033;
}

.page-heading {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 28px;
  padding-bottom: 22px;
  border-bottom: 1px solid #e6eaf0;
}

.page-heading h1 {
  margin: 2px 0 8px;
  font-size: 28px;
  letter-spacing: -0.5px;
}

.page-heading p,
.heading-note span {
  margin: 0;
  color: #687386;
  line-height: 1.6;
}

.eyebrow {
  color: #356ae6 !important;
  font-size: 12px;
  font-weight: 700;
  letter-spacing: 1.2px;
}

.heading-note {
  max-width: 330px;
  padding-left: 18px;
  border-left: 3px solid #356ae6;
}

.heading-note strong,
.heading-note span {
  display: block;
}

.metric-strip {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  margin: 20px 0;
  border-top: 1px solid #e6eaf0;
  border-bottom: 1px solid #e6eaf0;
}

.metric-strip div {
  padding: 16px 18px;
  border-right: 1px solid #e6eaf0;
}

.metric-strip div:last-child {
  border-right: 0;
}

.metric-strip span,
.title-cell span {
  display: block;
  color: #7a8496;
  font-size: 12px;
}

.metric-strip strong {
  display: block;
  margin-top: 5px;
  font-size: 22px;
}

.workspace {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 390px;
  gap: 24px;
  align-items: start;
}

.primary-workspace {
  min-width: 0;
}

.toolbar,
.context-actions,
.result-recorder,
.execution-actions {
  display: flex;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 14px;
}

.result-recorder {
  margin-top: 10px;
}

.result-recorder .el-select {
  flex: 1;
}

.title-cell strong {
  display: block;
  margin-bottom: 4px;
}

.context-inspector {
  position: sticky;
  top: 16px;
  padding-left: 22px;
  border-left: 1px solid #e6eaf0;
}

.inspector-heading,
.execution-title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.inspector-heading h2 {
  margin: 2px 0 0;
  font-size: 20px;
}

.context-fields,
.form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.context-inspector .el-select,
.sales-content-dialog .el-select {
  width: 100%;
}

.inspector-section {
  margin-top: 24px;
  padding-top: 18px;
  border-top: 1px solid #e6eaf0;
}

.inspector-section h3 {
  margin: 0 0 12px;
  font-size: 15px;
}

.recommendation-list article,
.execution-list article {
  padding: 14px 0;
  border-bottom: 1px solid #eef1f5;
}

.recommendation-list article > div:first-child {
  display: flex;
  align-items: center;
  gap: 8px;
  color: #7a8496;
  font-size: 12px;
}

.recommendation-list h4 {
  margin: 10px 0 6px;
}

.recommendation-list p,
.execution-list p {
  margin: 0;
  color: #5c6678;
  line-height: 1.6;
  white-space: pre-wrap;
}

.recommendation-list footer {
  margin-top: 8px;
}

.execution-actions {
  justify-content: flex-start;
  margin: 6px 0 0;
}

@media (max-width: 980px) {
  .workspace {
    grid-template-columns: 1fr;
  }

  .context-inspector {
    position: static;
    padding: 22px 0 0;
    border-top: 1px solid #e6eaf0;
    border-left: 0;
  }
}

@media (max-width: 768px) {
  .sales-content-page {
    padding: 14px;
  }

  .page-heading {
    align-items: flex-start;
    flex-direction: column;
  }

  .heading-note {
    max-width: none;
  }

  .metric-strip {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .metric-strip div:nth-child(2) {
    border-right: 0;
  }

  .context-fields,
  .form-grid {
    grid-template-columns: 1fr;
  }

  .toolbar {
    align-items: stretch;
    flex-direction: column;
  }

  .toolbar .el-select,
  .toolbar .el-button {
    width: 100%;
  }

  ::v-deep .sales-content-dialog {
    width: calc(100vw - 24px) !important;
    margin-top: 5vh !important;
  }
}
</style>
