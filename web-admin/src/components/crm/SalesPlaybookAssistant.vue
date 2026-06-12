<template>
  <el-drawer
    :visible="visible"
    :title="`${objectLabel}内容助手`"
    size="420px"
    custom-class="sales-playbook-assistant"
    @open="loadAssistant"
    @update:visible="$emit('update:visible', $event)"
  >
    <div class="assistant-body" v-loading="loading">
      <div class="assistant-context">
        <div>
          <span>当前对象</span>
          <strong>{{ objectLabel }} #{{ objectId }}</strong>
        </div>
        <el-select v-model="activeScene" size="small" @change="loadAssistant">
          <el-option label="阶段推进" value="stage" />
          <el-option label="报价确认" value="quote" />
          <el-option label="续约处理" value="renewal" />
          <el-option label="工单关闭" value="ticket" />
        </el-select>
      </div>

      <section>
        <div class="section-title">
          <strong>推荐内容</strong>
          <span>按行业、阶段、客户类型和角色匹配</span>
        </div>
        <article v-for="item in recommendations" :key="item.id" class="assistant-item">
          <div class="item-meta">{{ contentTypeLabel(item.contentType) }} · {{ item.recommendationReason || '通用内容' }}</div>
          <h4>{{ item.title }}</h4>
          <p>{{ item.contentBody }}</p>
          <div class="item-actions">
            <el-button type="text" size="mini" @click="copyContent(item)">复制</el-button>
            <el-button type="text" size="mini" @click="applyContent(item)">标记应用</el-button>
          </div>
        </article>
        <el-empty v-if="!loading && !recommendations.length" description="暂无匹配内容" :image-size="58" />
      </section>

      <section>
        <div class="section-title">
          <strong>Playbook 检查项</strong>
          <el-button type="text" size="mini" @click="materializeChecklist">生成清单</el-button>
        </div>
        <article v-for="item in executions" :key="item.executionId" class="assistant-item">
          <div class="execution-head">
            <h4>{{ item.title }}</h4>
            <el-tag size="mini" :type="executionTag(item.executionStatus)">{{ executionLabel(item.executionStatus) }}</el-tag>
          </div>
          <p>{{ item.description || item.recommendationReason }}</p>
          <div v-if="item.executionStatus === 'pending'" class="item-actions">
            <el-button type="text" size="mini" @click="completeExecution(item)">完成</el-button>
            <el-button type="text" size="mini" @click="skipExecution(item)">跳过</el-button>
          </div>
        </article>
        <el-empty v-if="!loading && !executions.length" description="尚未生成检查清单" :image-size="58" />
      </section>

      <div class="assistant-boundary">
        内容由租户管理员人工维护，第一版不使用 AI 生成，也不触发外部消息或外部工单。
      </div>
    </div>
  </el-drawer>
</template>

<script>
import {
  fetchTenantSalesContentRecommendations,
  fetchTenantPlaybookExecutions,
  materializeTenantPlaybook,
  recordTenantSalesContentUsage,
  updateTenantPlaybookExecution
} from '../../api/tenant'

// 销售内容助手，在真实 CRM 对象页面内展示推荐内容并执行对应 Playbook 检查项。
export default {
  name: 'SalesPlaybookAssistant',
  props: {
    visible: {
      type: Boolean,
      default: false
    },
    objectType: {
      type: String,
      required: true
    },
    objectId: {
      type: [Number, String],
      default: null
    },
    sceneType: {
      type: String,
      default: 'stage'
    }
  },
  data() {
    return {
      loading: false,
      activeScene: this.sceneType,
      recommendations: [],
      executions: []
    }
  },
  computed: {
    objectLabel() {
      return {
        lead: '线索',
        customer: '客户',
        opportunity: '商机',
        quote: '报价',
        contract: '合同',
        renewal: '续约',
        ticket: '工单'
      }[this.objectType] || 'CRM 对象'
    }
  },
  watch: {
    // 外部切换场景时同步抽屉当前场景。
    sceneType(value) {
      this.activeScene = value || 'stage'
    }
  },
  methods: {
    // 打开抽屉时同时加载推荐内容和已有检查项执行状态。
    async loadAssistant() {
      if (!this.objectId) {
        return
      }
      this.loading = true
      const params = { objectType: this.objectType, objectId: Number(this.objectId) }
      try {
        const [contentResponse, executionResponse] = await Promise.all([
          fetchTenantSalesContentRecommendations(params),
          fetchTenantPlaybookExecutions(params)
        ])
        this.recommendations = contentResponse.data.data || []
        this.executions = executionResponse.data.data || []
      } catch (error) {
        this.recommendations = []
        this.executions = []
        this.$message.error('对象不存在或当前角色无权读取')
      } finally {
        this.loading = false
      }
    },
    // 为当前对象生成所选场景的检查清单，重复操作由后端幂等保护。
    async materializeChecklist() {
      if (!this.objectId) {
        return
      }
      const response = await materializeTenantPlaybook({
        objectType: this.objectType,
        objectId: Number(this.objectId),
        sceneType: this.activeScene
      })
      this.executions = response.data.data || []
      this.$message.success('检查清单已生成')
    },
    // 复制内容成功后再记录复制动作。
    async copyContent(item) {
      try {
        await navigator.clipboard.writeText(item.contentBody || '')
        await this.recordUsage(item.id, 'copy')
        this.$message.success('内容已复制')
      } catch (error) {
        this.$message.error('浏览器未允许复制')
      }
    },
    // 标记内容已应用到当前对象。
    async applyContent(item) {
      await this.recordUsage(item.id, 'apply')
      this.$message.success('已记录应用')
    },
    // 完成当前检查项并刷新执行状态。
    async completeExecution(item) {
      await updateTenantPlaybookExecution(item.executionId, { status: 'completed' })
      await this.loadAssistant()
    },
    // 跳过检查项前要求填写原因，取消输入不改变状态。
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
        await this.loadAssistant()
      } catch (error) {
        // 用户取消输入时保持当前状态。
      }
    },
    // 记录内容动作时只上传内容编号和对象标识，不上传正文或租户编号。
    recordUsage(contentId, actionType) {
      return recordTenantSalesContentUsage(contentId, {
        objectType: this.objectType,
        objectId: Number(this.objectId),
        actionType
      })
    },
    contentTypeLabel(value) {
      return { talk: '销售话术', quote: '报价说明', renewal: '续约模板', ticket: '工单模板' }[value] || value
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
.assistant-body {
  padding: 0 20px 24px;
}

.assistant-context,
.section-title,
.execution-head,
.item-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.assistant-context {
  padding: 14px 0 18px;
  border-bottom: 1px solid #e6eaf0;
}

.assistant-context span,
.assistant-context strong {
  display: block;
}

.assistant-context span,
.section-title span,
.item-meta {
  color: #7a8496;
  font-size: 12px;
}

section {
  margin-top: 22px;
}

.section-title {
  margin-bottom: 6px;
}

.assistant-item {
  padding: 14px 0;
  border-bottom: 1px solid #edf0f4;
}

.assistant-item h4 {
  margin: 6px 0;
}

.assistant-item p {
  margin: 0;
  color: #5d6879;
  line-height: 1.6;
  white-space: pre-wrap;
}

.item-actions {
  justify-content: flex-start;
  margin-top: 6px;
}

.assistant-boundary {
  margin-top: 24px;
  padding: 12px 0;
  color: #7a8496;
  font-size: 12px;
  line-height: 1.6;
  border-top: 1px solid #e6eaf0;
}

@media (max-width: 768px) {
  ::v-deep .sales-playbook-assistant {
    width: calc(100vw - 20px) !important;
  }
}
</style>
