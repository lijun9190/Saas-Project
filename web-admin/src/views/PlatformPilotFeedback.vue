<template>
  <section class="platform-pilot-feedback-page" v-loading="loading">
    <div class="page-head pilot-feedback-head">
      <div>
        <p class="eyebrow">平台管理后台</p>
        <h1>试点反馈</h1>
      </div>
      <div class="pilot-feedback-filters">
        <el-input-number
          v-model="tenantId"
          size="small"
          :min="1"
          controls-position="right"
          placeholder="租户ID"
          class="tenant-filter"
        />
        <el-select
          v-model="categoryFilter"
          clearable
          size="small"
          placeholder="分类"
          class="category-filter"
        >
          <el-option v-for="item in categoryOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
        <el-select
          v-model="statusFilter"
          clearable
          size="small"
          placeholder="状态"
          class="status-filter"
        >
          <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
        <el-button type="primary" size="small" icon="el-icon-search" @click="loadPilotFeedback">查询</el-button>
        <el-button size="small" @click="resetFilters">重置</el-button>
      </div>
    </div>

    <el-alert
      title="反馈和问题不得保存密码、Token、密钥、连接串、证书、附件本地路径或内部堆栈。"
      type="warning"
      show-icon
      :closable="false"
      class="sensitive-alert"
    />

    <div class="metric-grid pilot-feedback-metrics">
      <div class="metric"><span>反馈</span><strong>{{ filteredFeedbackRows.length }}</strong></div>
      <div class="metric"><span>问题</span><strong>{{ filteredIssueRows.length }}</strong></div>
      <div class="metric"><span>阻塞试点</span><strong>{{ blockingIssueCount }}</strong></div>
      <div class="metric"><span>待处理</span><strong>{{ pendingIssueCount }}</strong></div>
    </div>

    <div class="pilot-feedback-layout">
      <div class="section-panel pilot-feedback-panel">
        <div class="section-head">
          <div>
            <h2>反馈列表</h2>
            <p>只展示试点反馈基础字段，不展开租户业务明细。</p>
          </div>
          <el-button size="small" type="primary" @click="openFeedbackCreate">登记反馈</el-button>
        </div>
        <el-table :data="filteredFeedbackRows" size="small" border empty-text="暂无试点反馈">
          <el-table-column prop="id" label="ID" width="80" />
          <el-table-column label="标题" min-width="180">
            <template slot-scope="{ row }">{{ row.title || '-' }}</template>
          </el-table-column>
          <el-table-column label="分类" width="100">
            <template slot-scope="{ row }">{{ categoryLabel(row.category) }}</template>
          </el-table-column>
          <el-table-column label="优先级" width="100">
            <template slot-scope="{ row }">
              <el-tag size="mini" :type="priorityTagType(row.priority)">{{ priorityLabel(row.priority) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="100">
            <template slot-scope="{ row }">
              <el-tag size="mini" :type="statusTagType(row.status)">{{ statusLabel(row.status) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="relatedModule" label="模块" min-width="120" />
          <el-table-column prop="createdAt" label="创建时间" min-width="150" />
          <el-table-column label="操作" width="90">
            <template slot-scope="{ row }">
              <el-button type="text" @click="openDetail('feedback', row)">详情</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>

      <div class="section-panel pilot-issue-panel">
        <div class="section-head">
          <div>
            <h2>问题列表</h2>
            <p>处理状态和阻塞标记用于后续试点验收判断。</p>
          </div>
          <el-button size="small" type="primary" @click="openIssueCreate">登记问题</el-button>
        </div>
        <el-table :data="filteredIssueRows" size="small" border empty-text="暂无试点问题">
          <el-table-column prop="id" label="ID" width="80" />
          <el-table-column label="标题" min-width="180">
            <template slot-scope="{ row }">{{ row.title || '-' }}</template>
          </el-table-column>
          <el-table-column label="分类" width="100">
            <template slot-scope="{ row }">{{ categoryLabel(row.category) }}</template>
          </el-table-column>
          <el-table-column label="优先级" width="100">
            <template slot-scope="{ row }">
              <el-tag size="mini" :type="priorityTagType(row.priority)">{{ priorityLabel(row.priority) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="100">
            <template slot-scope="{ row }">
              <el-tag size="mini" :type="statusTagType(row.status)">{{ statusLabel(row.status) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="阻塞" width="90">
            <template slot-scope="{ row }">
              <el-tag size="mini" :type="row.blockingPilot ? 'danger' : 'info'">
                {{ row.blockingPilot ? '阻塞' : '否' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="ownerUserId" label="负责人" width="100">
            <template slot-scope="{ row }">{{ row.ownerUserId || '-' }}</template>
          </el-table-column>
          <el-table-column label="操作" width="140">
            <template slot-scope="{ row }">
              <div class="pilot-feedback-actions">
                <el-button type="text" @click="openDetail('issue', row)">详情</el-button>
                <el-button type="text" @click="openHandling(row)">处理</el-button>
              </div>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <el-dialog :title="createDialogTitle" :visible.sync="createDialogVisible" width="620px">
      <el-form ref="createFormRef" :model="createForm" :rules="createRules" label-width="100px" size="small">
        <el-form-item label="标题" prop="title">
          <el-input v-model.trim="createForm.title" maxlength="160" show-word-limit />
        </el-form-item>
        <el-form-item label="来源" prop="source">
          <el-input v-model.trim="createForm.source" maxlength="64" placeholder="platform_ops" />
        </el-form-item>
        <el-form-item label="分类" prop="category">
          <el-select v-model="createForm.category" placeholder="请选择分类">
            <el-option v-for="item in categoryOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="优先级" prop="priority">
          <el-select v-model="createForm.priority" placeholder="请选择优先级">
            <el-option v-for="item in priorityOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="严重级别" prop="severity">
          <el-select v-model="createForm.severity" placeholder="请选择严重级别">
            <el-option v-for="item in severityOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-select v-model="createForm.status" placeholder="请选择状态">
            <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="关联模块" prop="relatedModule">
          <el-input v-model.trim="createForm.relatedModule" maxlength="64" />
        </el-form-item>
        <el-form-item label="描述" prop="description">
          <el-input
            v-model.trim="createForm.description"
            type="textarea"
            :rows="5"
            maxlength="2000"
            show-word-limit
          />
        </el-form-item>
        <template v-if="createType === 'issue'">
          <el-form-item label="负责人">
            <el-input-number v-model="createForm.ownerUserId" :min="1" controls-position="right" />
          </el-form-item>
          <el-form-item label="阻塞试点">
            <el-switch v-model="createForm.blockingPilot" />
          </el-form-item>
        </template>
      </el-form>
      <span slot="footer">
        <el-button @click="createDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveCreate">保存</el-button>
      </span>
    </el-dialog>

    <el-dialog title="试点反馈详情" :visible.sync="detailDialogVisible" width="640px">
      <el-descriptions v-if="detailRow" :column="2" border size="small">
        <el-descriptions-item label="类型">{{ detailType === 'issue' ? '问题' : '反馈' }}</el-descriptions-item>
        <el-descriptions-item label="编号">{{ detailRow.id }}</el-descriptions-item>
        <el-descriptions-item label="分类">{{ categoryLabel(detailRow.category) }}</el-descriptions-item>
        <el-descriptions-item label="状态">{{ statusLabel(detailRow.status) }}</el-descriptions-item>
        <el-descriptions-item label="优先级">{{ priorityLabel(detailRow.priority) }}</el-descriptions-item>
        <el-descriptions-item label="严重级别">{{ severityLabel(detailRow.severity) }}</el-descriptions-item>
        <el-descriptions-item label="关联模块">{{ detailRow.relatedModule || '-' }}</el-descriptions-item>
        <el-descriptions-item label="提交人">{{ detailRow.submittedByUserId || '-' }}</el-descriptions-item>
      </el-descriptions>
      <div v-if="detailRow" class="detail-block">
        <h3>{{ detailRow.title }}</h3>
        <p>{{ detailRow.description || '-' }}</p>
        <p v-if="detailType === 'issue'">处理备注：{{ detailRow.processingRemark || '-' }}</p>
        <p v-if="detailType === 'issue'">关闭原因：{{ detailRow.closeReason || '-' }}</p>
      </div>
      <span slot="footer">
        <el-button @click="detailDialogVisible = false">关闭</el-button>
      </span>
    </el-dialog>

    <el-dialog title="更新问题处理" :visible.sync="handlingDialogVisible" width="560px">
      <el-form class="handling-form" :model="handlingForm" label-width="100px" size="small">
        <el-form-item label="处理状态">
          <el-select v-model="handlingForm.status" placeholder="请选择处理状态">
            <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="优先级">
          <el-select v-model="handlingForm.priority" placeholder="请选择优先级">
            <el-option v-for="item in priorityOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="负责人">
          <el-input-number v-model="handlingForm.ownerUserId" :min="1" controls-position="right" />
        </el-form-item>
        <el-form-item label="阻塞试点">
          <el-switch v-model="handlingForm.blockingPilot" />
        </el-form-item>
        <el-form-item label="重复问题">
          <el-input-number v-model="handlingForm.duplicateOfIssueId" :min="1" controls-position="right" />
        </el-form-item>
        <el-form-item label="处理备注">
          <el-input
            v-model.trim="handlingForm.processingRemark"
            type="textarea"
            :rows="4"
            maxlength="1000"
            show-word-limit
          />
        </el-form-item>
        <el-form-item label="关闭原因">
          <el-input
            v-model.trim="handlingForm.closeReason"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-word-limit
          />
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button @click="handlingDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveHandling">保存</el-button>
      </span>
    </el-dialog>
  </section>
</template>

<script>
import {
  createPlatformPilotFeedback,
  createPlatformPilotIssue,
  fetchPlatformPilotFeedbacks,
  fetchPlatformPilotIssues,
  updatePlatformPilotIssueHandling
} from '../api/platform'

const categoryOptions = [
  { label: '缺陷', value: 'bug' },
  { label: '需求', value: 'requirement' },
  { label: '配置', value: 'configuration' },
  { label: '培训', value: 'training' },
  { label: '数据', value: 'data' }
]

const priorityOptions = [
  { label: '高', value: 'high' },
  { label: '中', value: 'medium' },
  { label: '低', value: 'low' }
]

const severityOptions = [
  { label: '严重', value: 'critical' },
  { label: '高', value: 'high' },
  { label: '中', value: 'medium' },
  { label: '低', value: 'low' }
]

const statusOptions = [
  { label: '新建', value: 'new' },
  { label: '处理中', value: 'processing' },
  { label: '待确认', value: 'pending_confirm' },
  { label: '已关闭', value: 'closed' }
]

// 生成平台登记表单的默认值，保证反馈和问题共用同一套受控字段。
function createDefaultForm() {
  return {
    title: '',
    source: 'platform_ops',
    category: 'bug',
    priority: 'medium',
    severity: 'medium',
    status: 'new',
    relatedModule: '',
    description: '',
    ownerUserId: undefined,
    blockingPilot: false
  }
}

// 将接口返回值统一规整为数组，避免空响应导致表格渲染异常。
function normalizeRows(rows) {
  return Array.isArray(rows) ? rows : []
}

export default {
  name: 'PlatformPilotFeedback',
  // 初始化平台试点反馈页面的筛选、列表和弹窗状态。
  data() {
    return {
      loading: false,
      saving: false,
      tenantId: undefined,
      categoryFilter: '',
      statusFilter: '',
      feedbackRows: [],
      issueRows: [],
      createType: 'feedback',
      createDialogVisible: false,
      createForm: createDefaultForm(),
      detailDialogVisible: false,
      detailType: 'feedback',
      detailRow: null,
      handlingDialogVisible: false,
      handlingIssue: null,
      handlingForm: {
        status: 'processing',
        priority: 'medium',
        ownerUserId: undefined,
        blockingPilot: false,
        duplicateOfIssueId: undefined,
        processingRemark: '',
        closeReason: ''
      },
      categoryOptions,
      priorityOptions,
      severityOptions,
      statusOptions,
      createRules: {
        title: [{ required: true, message: '请输入标题', trigger: 'blur' }],
        source: [{ required: true, message: '请输入来源', trigger: 'blur' }],
        category: [{ required: true, message: '请选择分类', trigger: 'change' }],
        priority: [{ required: true, message: '请选择优先级', trigger: 'change' }],
        severity: [{ required: true, message: '请选择严重级别', trigger: 'change' }],
        status: [{ required: true, message: '请选择状态', trigger: 'change' }],
        relatedModule: [{ required: true, message: '请输入关联模块', trigger: 'blur' }],
        description: [{ required: true, message: '请输入描述', trigger: 'blur' }]
      }
    }
  },
  computed: {
    // 根据分类和状态筛选平台反馈列表，避免服务端接口承担页面临时筛选。
    filteredFeedbackRows() {
      return this.feedbackRows.filter(row => this.matchesFilters(row))
    },
    // 根据分类和状态筛选问题列表，并保留阻塞状态用于验收看板复用。
    filteredIssueRows() {
      return this.issueRows.filter(row => this.matchesFilters(row))
    },
    // 统计仍标记为阻塞试点的问题数量。
    blockingIssueCount() {
      return this.filteredIssueRows.filter(row => row.blockingPilot).length
    },
    // 统计未关闭问题数量，帮助运营优先处理。
    pendingIssueCount() {
      return this.filteredIssueRows.filter(row => row.status !== 'closed').length
    },
    // 根据当前登记类型切换弹窗标题。
    createDialogTitle() {
      return this.createType === 'issue' ? '登记试点问题' : '登记试点反馈'
    }
  },
  methods: {
    // 按租户编号加载反馈与问题列表，接口只返回基础记录和处理字段。
    async loadPilotFeedback() {
      if (!this.tenantId) {
        this.$message.warning('请输入租户ID')
        return
      }
      this.loading = true
      try {
        const feedbackResponse = await fetchPlatformPilotFeedbacks(this.tenantId)
        const issueResponse = await fetchPlatformPilotIssues(this.tenantId)
        this.feedbackRows = normalizeRows(feedbackResponse.data.data)
        this.issueRows = normalizeRows(issueResponse.data.data)
      } finally {
        this.loading = false
      }
    },
    // 清空临时筛选项但保留租户编号，便于运营继续查看同一租户。
    resetFilters() {
      this.categoryFilter = ''
      this.statusFilter = ''
    },
    // 判断单条记录是否命中页面筛选条件。
    matchesFilters(row) {
      if (this.categoryFilter && row.category !== this.categoryFilter) {
        return false
      }
      return !this.statusFilter || row.status === this.statusFilter
    },
    // 打开平台代登记反馈弹窗。
    openFeedbackCreate() {
      this.createType = 'feedback'
      this.createForm = createDefaultForm()
      this.createDialogVisible = true
    },
    // 打开平台代登记问题弹窗，默认标记为新建处理中。
    openIssueCreate() {
      this.createType = 'issue'
      this.createForm = createDefaultForm()
      this.createDialogVisible = true
    },
    // 保存平台登记记录，反馈和问题分别调用后端受控入口。
    saveCreate() {
      this.$refs.createFormRef.validate(async valid => {
        if (!valid || !this.tenantId) {
          if (!this.tenantId) {
            this.$message.warning('请输入租户ID')
          }
          return
        }
        this.saving = true
        try {
          if (this.createType === 'issue') {
            await createPlatformPilotIssue(this.tenantId, this.createForm)
          } else {
            await createPlatformPilotFeedback(this.tenantId, this.createForm)
          }
          this.createDialogVisible = false
          await this.loadPilotFeedback()
        } finally {
          this.saving = false
        }
      })
    },
    // 打开反馈或问题详情弹窗，详情只展示安全基础字段。
    openDetail(type, row) {
      this.detailType = type
      this.detailRow = row
      this.detailDialogVisible = true
    },
    // 打开问题处理弹窗，将当前处理字段拷贝为可编辑表单。
    openHandling(row) {
      this.handlingIssue = row
      this.handlingForm = {
        status: row.status || 'processing',
        priority: row.priority || 'medium',
        ownerUserId: row.ownerUserId || undefined,
        blockingPilot: Boolean(row.blockingPilot),
        duplicateOfIssueId: row.duplicateOfIssueId || undefined,
        processingRemark: row.processingRemark || '',
        closeReason: row.closeReason || ''
      }
      this.handlingDialogVisible = true
    },
    // 保存问题处理状态，关闭状态由后端再次校验关闭原因。
    async saveHandling() {
      if (!this.tenantId || !this.handlingIssue) {
        return
      }
      this.saving = true
      try {
        await updatePlatformPilotIssueHandling(this.tenantId, this.handlingIssue.id, this.handlingForm)
        this.handlingDialogVisible = false
        await this.loadPilotFeedback()
      } finally {
        this.saving = false
      }
    },
    categoryLabel(value) {
      return this.optionLabel(categoryOptions, value)
    },
    priorityLabel(value) {
      return this.optionLabel(priorityOptions, value)
    },
    severityLabel(value) {
      return this.optionLabel(severityOptions, value)
    },
    statusLabel(value) {
      return this.optionLabel(statusOptions, value)
    },
    // 从枚举选项中读取中文标签，未知值保留原始值便于排查数据问题。
    optionLabel(options, value) {
      const item = options.find(option => option.value === value)
      return item ? item.label : value || '-'
    },
    priorityTagType(value) {
      if (value === 'high') {
        return 'danger'
      }
      if (value === 'medium') {
        return 'warning'
      }
      return 'info'
    },
    statusTagType(value) {
      if (value === 'closed') {
        return 'success'
      }
      if (value === 'processing' || value === 'pending_confirm') {
        return 'warning'
      }
      return 'info'
    }
  }
}
</script>

<style scoped>
.platform-pilot-feedback-page {
  color: #111827;
}

.pilot-feedback-head {
  align-items: flex-start;
}

.pilot-feedback-filters {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  justify-content: flex-end;
  max-width: 680px;
}

.tenant-filter,
.category-filter,
.status-filter {
  width: 150px;
}

.sensitive-alert {
  margin-bottom: 16px;
}

.pilot-feedback-metrics {
  margin-bottom: 18px;
}

.pilot-feedback-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 18px;
}

.pilot-feedback-panel,
.pilot-issue-panel {
  overflow: hidden;
}

.section-head p {
  margin: 6px 0 0;
  color: #64748b;
  font-size: 13px;
}

.pilot-feedback-actions {
  display: flex;
  gap: 10px;
  align-items: center;
  white-space: nowrap;
}

.detail-block {
  margin-top: 16px;
  color: #374151;
  line-height: 1.7;
}

.detail-block h3 {
  margin: 0 0 8px;
  color: #111827;
  font-size: 16px;
}

.handling-form {
  display: grid;
  gap: 2px;
}

@media (max-width: 900px) {
  .pilot-feedback-filters {
    justify-content: flex-start;
  }

  .tenant-filter,
  .category-filter,
  .status-filter {
    width: 100%;
  }

  .pilot-feedback-actions {
    flex-wrap: wrap;
    gap: 4px 10px;
    white-space: normal;
  }

  .handling-form {
    display: block;
  }
}
</style>
