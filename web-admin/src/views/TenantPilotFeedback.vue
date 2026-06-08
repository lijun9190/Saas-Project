<template>
  <section class="tenant-pilot-feedback-page" v-loading="loading">
    <div class="page-head tenant-feedback-head">
      <div>
        <p class="eyebrow">租户后台</p>
        <h1>试点反馈</h1>
      </div>
      <div class="tenant-feedback-actions">
        <el-button type="primary" size="small" icon="el-icon-refresh" @click="loadFeedbackRows">刷新</el-button>
      </div>
    </div>

    <el-alert
      title="不得包含明显凭据、连接串或内部堆栈。请只描述现象、影响范围和期望处理结果。"
      type="warning"
      show-icon
      :closable="false"
      class="sensitive-alert"
    />

    <div class="tenant-feedback-layout">
      <div class="section-panel tenant-submit-panel">
        <div class="section-head">
          <h2>提交反馈</h2>
        </div>
        <el-form
          ref="feedbackFormRef"
          class="tenant-feedback-form"
          :model="feedbackForm"
          :rules="feedbackRules"
          label-width="96px"
          size="small"
        >
          <el-form-item label="标题" prop="title">
            <el-input v-model.trim="feedbackForm.title" maxlength="160" show-word-limit />
          </el-form-item>
          <el-form-item label="分类" prop="category">
            <el-select v-model="feedbackForm.category" placeholder="请选择分类">
              <el-option v-for="item in categoryOptions" :key="item.value" :label="item.label" :value="item.value" />
            </el-select>
          </el-form-item>
          <el-form-item label="优先级" prop="priority">
            <el-select v-model="feedbackForm.priority" placeholder="请选择优先级">
              <el-option v-for="item in priorityOptions" :key="item.value" :label="item.label" :value="item.value" />
            </el-select>
          </el-form-item>
          <el-form-item label="严重级别" prop="severity">
            <el-select v-model="feedbackForm.severity" placeholder="请选择严重级别">
              <el-option v-for="item in severityOptions" :key="item.value" :label="item.label" :value="item.value" />
            </el-select>
          </el-form-item>
          <el-form-item label="关联模块" prop="relatedModule">
            <el-input v-model.trim="feedbackForm.relatedModule" maxlength="64" />
          </el-form-item>
          <el-form-item label="描述" prop="description">
            <el-input
              v-model.trim="feedbackForm.description"
              type="textarea"
              :rows="6"
              maxlength="2000"
              show-word-limit
            />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="submitting" @click="submitFeedback">提交</el-button>
            <el-button @click="resetForm">重置</el-button>
          </el-form-item>
        </el-form>
      </div>

      <div class="section-panel tenant-feedback-list-panel">
        <div class="section-head">
          <div>
            <h2>我的试点反馈</h2>
            <p>仅展示当前租户提交的反馈基础字段。</p>
          </div>
        </div>
        <el-table :data="feedbackRows" size="small" border empty-text="暂无试点反馈">
          <el-table-column prop="id" label="ID" width="80" />
          <el-table-column prop="title" label="标题" min-width="180" />
          <el-table-column label="分类" width="100">
            <template slot-scope="{ row }">{{ optionLabel(categoryOptions, row.category) }}</template>
          </el-table-column>
          <el-table-column label="状态" width="100">
            <template slot-scope="{ row }">
              <el-tag size="mini" :type="statusTagType(row.status)">{{ statusLabel(row.status) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="优先级" width="100">
            <template slot-scope="{ row }">{{ optionLabel(priorityOptions, row.priority) }}</template>
          </el-table-column>
          <el-table-column prop="relatedModule" label="模块" min-width="120" />
          <el-table-column prop="createdAt" label="提交时间" min-width="150" />
          <el-table-column label="操作" width="90">
            <template slot-scope="{ row }">
              <el-button type="text" @click="openDetail(row)">详情</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <el-dialog title="反馈详情" :visible.sync="detailDialogVisible" width="620px">
      <el-descriptions v-if="detailRow" :column="2" border size="small">
        <el-descriptions-item label="编号">{{ detailRow.id }}</el-descriptions-item>
        <el-descriptions-item label="状态">{{ statusLabel(detailRow.status) }}</el-descriptions-item>
        <el-descriptions-item label="分类">{{ optionLabel(categoryOptions, detailRow.category) }}</el-descriptions-item>
        <el-descriptions-item label="优先级">{{ optionLabel(priorityOptions, detailRow.priority) }}</el-descriptions-item>
        <el-descriptions-item label="严重级别">
          {{ optionLabel(severityOptions, detailRow.severity) }}
        </el-descriptions-item>
        <el-descriptions-item label="关联模块">{{ detailRow.relatedModule || '-' }}</el-descriptions-item>
      </el-descriptions>
      <div v-if="detailRow" class="detail-block">
        <h3>{{ detailRow.title }}</h3>
        <p>{{ detailRow.description || '-' }}</p>
      </div>
      <span slot="footer">
        <el-button @click="detailDialogVisible = false">关闭</el-button>
      </span>
    </el-dialog>
  </section>
</template>

<script>
import { fetchTenantPilotFeedbacks, submitTenantPilotFeedback } from '../api/tenant'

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

// 生成租户反馈默认表单，租户编号和提交人只由后端登录态决定。
function createDefaultFeedbackForm() {
  return {
    title: '',
    category: 'bug',
    priority: 'medium',
    severity: 'medium',
    relatedModule: '',
    description: ''
  }
}

// 前端先拦截明显凭据和连接串，后端仍会做最终敏感内容校验。
function containsSensitiveCredential(value) {
  const text = String(value || '').toLowerCase()
  return [
    /password\s*=/,
    /pwd\s*=/,
    /secret\s*=/,
    /token\s*[:=]/,
    /api[_-]?key\s*[:=]/,
    /jdbc:mysql:\/\//,
    /mongodb(\+srv)?:\/\//,
    /-----begin .*private key-----/,
    /exception in thread/,
    /at\s+[\w.$]+\([\w.]+:\d+\)/
  ].some(pattern => pattern.test(text))
}

// 将接口返回值统一规整为数组，保证空响应下表格稳定。
function normalizeRows(rows) {
  return Array.isArray(rows) ? rows : []
}

export default {
  name: 'TenantPilotFeedback',
  // 初始化租户试点反馈提交表单、反馈列表和详情弹窗状态。
  data() {
    return {
      loading: false,
      submitting: false,
      feedbackRows: [],
      feedbackForm: createDefaultFeedbackForm(),
      detailDialogVisible: false,
      detailRow: null,
      categoryOptions,
      priorityOptions,
      severityOptions,
      feedbackRules: {
        title: [{ required: true, message: '请输入标题', trigger: 'blur' }],
        category: [{ required: true, message: '请选择分类', trigger: 'change' }],
        priority: [{ required: true, message: '请选择优先级', trigger: 'change' }],
        severity: [{ required: true, message: '请选择严重级别', trigger: 'change' }],
        relatedModule: [{ required: true, message: '请输入关联模块', trigger: 'blur' }],
        description: [{ required: true, message: '请输入描述', trigger: 'blur' }]
      }
    }
  },
  created() {
    this.loadFeedbackRows()
  },
  methods: {
    // 加载当前租户反馈列表，后端根据登录态限制租户范围。
    async loadFeedbackRows() {
      this.loading = true
      try {
        const response = await fetchTenantPilotFeedbacks()
        this.feedbackRows = normalizeRows(response.data.data)
      } finally {
        this.loading = false
      }
    },
    // 提交租户站内反馈，明显敏感内容在前端阻断后再调用后端。
    submitFeedback() {
      this.$refs.feedbackFormRef.validate(async valid => {
        if (!valid) {
          return
        }
        const content = [
          this.feedbackForm.title,
          this.feedbackForm.relatedModule,
          this.feedbackForm.description
        ].join('\n')
        if (containsSensitiveCredential(content)) {
          this.$message.error('不得包含明显凭据、连接串或内部堆栈')
          return
        }
        this.submitting = true
        try {
          await submitTenantPilotFeedback(this.feedbackForm)
          this.resetForm()
          await this.loadFeedbackRows()
        } finally {
          this.submitting = false
        }
      })
    },
    // 重置反馈表单到默认受控枚举值。
    resetForm() {
      this.feedbackForm = createDefaultFeedbackForm()
      if (this.$refs.feedbackFormRef) {
        this.$nextTick(() => this.$refs.feedbackFormRef.clearValidate())
      }
    },
    // 打开本租户反馈详情，仅展示反馈基础字段。
    openDetail(row) {
      this.detailRow = row
      this.detailDialogVisible = true
    },
    // 从选项表读取中文标签，未知值保留原文方便排查。
    optionLabel(options, value) {
      const item = options.find(option => option.value === value)
      return item ? item.label : value || '-'
    },
    statusLabel(value) {
      return {
        new: '新建',
        processing: '处理中',
        pending_confirm: '待确认',
        closed: '已关闭'
      }[value] || value || '-'
    },
    statusTagType(value) {
      if (value === 'closed') {
        return 'success'
      }
      if (value === 'processing' || value === 'pending_confirm') {
        return 'warning'
      }
      return 'info'
    },
    containsSensitiveCredential
  }
}
</script>

<style scoped>
.tenant-pilot-feedback-page {
  color: #111827;
}

.tenant-feedback-head {
  align-items: flex-start;
}

.tenant-feedback-actions {
  display: flex;
  justify-content: flex-end;
}

.sensitive-alert {
  margin-bottom: 16px;
}

.tenant-feedback-layout {
  display: grid;
  grid-template-columns: minmax(320px, 420px) minmax(0, 1fr);
  gap: 18px;
  align-items: start;
}

.tenant-submit-panel,
.tenant-feedback-list-panel {
  overflow: hidden;
}

.tenant-feedback-form {
  max-width: 520px;
}

.section-head p {
  margin: 6px 0 0;
  color: #64748b;
  font-size: 13px;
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

@media (max-width: 900px) {
  .tenant-feedback-layout {
    grid-template-columns: minmax(0, 1fr);
  }

  .tenant-feedback-form {
    max-width: none;
  }

  .tenant-feedback-actions {
    justify-content: flex-start;
  }
}
</style>
