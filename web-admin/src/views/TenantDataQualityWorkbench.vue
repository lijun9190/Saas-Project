<template>
  <section class="data-quality-workbench">
    <div class="page-header">
      <div>
        <h1>数据质量工作台</h1>
        <p>集中处理重复、缺失、金额异常、未关联和长期无活动治理项。</p>
      </div>
      <el-button type="primary" icon="el-icon-refresh" :loading="scanLoading" @click="scanTasks">生成治理任务</el-button>
    </div>

    <section class="metric-grid" v-loading="dashboardLoading">
      <div v-for="metric in dashboardMetrics" :key="metric.code">
        <span>{{ metric.name }}</span>
        <strong>{{ metric.count || 0 }}</strong>
      </div>
    </section>

    <section class="toolbar">
      <el-select v-model="filters.status" size="small" clearable placeholder="处理状态" @change="loadTasks">
        <el-option label="待处理" value="pending" />
        <el-option label="已处理" value="resolved" />
        <el-option label="已忽略" value="ignored" />
      </el-select>
      <el-select v-model="filters.issueType" size="small" clearable placeholder="问题类型" @change="loadTasks">
        <el-option label="重复数据" value="duplicate" />
        <el-option label="缺失字段" value="missing_field" />
        <el-option label="金额异常" value="abnormal_amount" />
        <el-option label="缺少关联" value="missing_relation" />
        <el-option label="长期无活动" value="stale_activity" />
      </el-select>
      <el-select v-model="filters.objectType" size="small" clearable placeholder="对象类型" @change="loadTasks">
        <el-option label="客户" value="customer" />
        <el-option label="线索" value="lead" />
        <el-option label="商机" value="opportunity" />
      </el-select>
      <tenant-member-select v-model="filters.ownerUserId" size="small" placeholder="负责人" @change="loadTasks" />
      <el-button size="small" icon="el-icon-refresh-left" @click="resetFilters">重置</el-button>
    </section>

    <section class="task-panel">
      <el-table :data="tasks" size="small" border v-loading="tasksLoading" empty-text="暂无治理任务">
        <el-table-column prop="issueLabel" label="问题" width="120" />
        <el-table-column prop="objectType" label="对象" width="90" />
        <el-table-column prop="objectId" label="对象ID" width="100" />
        <el-table-column prop="ownerUserId" label="负责人" width="90" />
        <el-table-column prop="issueSummary" label="问题摘要" min-width="220" />
        <el-table-column prop="suggestedAction" label="建议动作" min-width="180" />
        <el-table-column label="处理记录" min-width="160">
          <template slot-scope="{ row }">
            <span v-if="!handleRecords(row).length">暂无</span>
            <span v-else>{{ handleRecords(row).map(item => item.action).join('、') }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="330" fixed="right">
          <template slot-scope="{ row }">
            <el-button type="text" @click="openObjectDetail(row)">跳转修正</el-button>
            <el-button type="text" @click="markTask(row, 'resolve')">标记已处理</el-button>
            <el-button type="text" @click="markTask(row, 'ignore')">忽略</el-button>
            <el-button type="text" @click="assignTask(row)">分配负责人</el-button>
            <el-button v-if="row.issueType === 'duplicate'" type="text" @click="openMergePreview(row)">安全合并预览</el-button>
          </template>
        </el-table-column>
      </el-table>
    </section>

    <el-dialog title="安全合并预览" :visible.sync="mergeDialogVisible" width="560px">
      <div v-if="mergePreview">
        <p>主记录：{{ mergePreview.primaryObjectId }}</p>
        <p>候选对象：{{ (mergePreview.candidateObjectIds || []).join('、') }}</p>
        <el-alert title="仅预览影响范围，不会直接合并、删除或覆盖业务数据。" type="info" :closable="false" show-icon />
      </div>
    </el-dialog>
  </section>
</template>

<script>
import {
  createTenantDataQualityTasks,
  fetchTenantDataQualityDashboard,
  fetchTenantDataQualityTasks,
  previewTenantDataQualityMerge,
  updateTenantDataQualityTask
} from '../api/tenant'
import TenantMemberSelect from '../components/crm/TenantMemberSelect.vue'

export default {
  name: 'TenantDataQualityWorkbench',
  components: { TenantMemberSelect },
  data() {
    return {
      dashboardLoading: false,
      tasksLoading: false,
      scanLoading: false,
      dashboard: {},
      tasks: [],
      filters: {
        status: 'pending',
        issueType: '',
        objectType: '',
        ownerUserId: ''
      },
      mergeDialogVisible: false,
      mergePreview: null
    }
  },
  computed: {
    dashboardMetrics() {
      return this.dashboard.metrics || []
    }
  },
  created() {
    this.loadDashboard()
    this.loadTasks()
  },
  methods: {
    // 加载仪表盘指标，指标仅来自后端当前可见范围。
    async loadDashboard() {
      this.dashboardLoading = true
      try {
        const response = await fetchTenantDataQualityDashboard()
        this.dashboard = response.data.data || {}
      } finally {
        this.dashboardLoading = false
      }
    },
    // 加载统一治理任务，前端不提交租户编号。
    async loadTasks() {
      this.tasksLoading = true
      try {
        const response = await fetchTenantDataQualityTasks(this.buildParams())
        this.tasks = response.data.data || []
      } finally {
        this.tasksLoading = false
      }
    },
    buildParams() {
      const params = {}
      Object.keys(this.filters).forEach(key => {
        if (this.filters[key]) {
          params[key] = this.filters[key]
        }
      })
      return params
    },
    resetFilters() {
      this.filters = { status: 'pending', issueType: '', objectType: '', ownerUserId: '' }
      this.loadTasks()
    },
    // 触发服务端扫描，扫描只生成治理任务，不自动修正数据。
    async scanTasks() {
      this.scanLoading = true
      try {
        await createTenantDataQualityTasks()
        this.$message.success('治理任务已生成')
        await Promise.all([this.loadDashboard(), this.loadTasks()])
      } catch (error) {
        this.$message.error('治理任务生成失败')
      } finally {
        this.scanLoading = false
      }
    },
    // 标记任务处理状态，具体权限和状态白名单由后端校验。
    async markTask(row, action) {
      await updateTenantDataQualityTask(row.id, { action, remark: action === 'resolve' ? '工作台标记已处理' : '工作台标记忽略' })
      this.$message.success(action === 'resolve' ? '已标记处理' : '已忽略')
      await this.loadTasks()
    },
    // 分配负责人只更新治理任务负责人，不直接改业务对象负责人。
    async assignTask(row) {
      const targetOwnerUserId = this.filters.ownerUserId || row.ownerUserId
      if (!targetOwnerUserId) {
        this.$message.warning('请先选择负责人')
        return
      }
      await updateTenantDataQualityTask(row.id, { action: 'assign_owner', targetOwnerUserId, remark: '工作台分配负责人' })
      this.$message.success('已分配负责人')
      await this.loadTasks()
    },
    openObjectDetail(row) {
      if (row.routePath) {
        this.$router.push(row.routePath)
      }
    },
    // 打开合并预览，候选对象由当前任务对象占位，真实合并仍需后续人工确认流程。
    async openMergePreview(row) {
      const candidateObjectIds = row.candidateObjectIds || [row.objectId, row.objectId]
      const response = await previewTenantDataQualityMerge(row.id, {
        candidateObjectIds,
        primaryObjectId: row.objectId
      })
      this.mergePreview = response.data.data || {}
      this.mergeDialogVisible = true
    },
    handleRecords(row) {
      return Array.isArray(row.handleRecords) ? row.handleRecords : []
    }
  }
}
</script>

<style scoped>
.data-quality-workbench {
  padding: 24px;
}

.page-header,
.toolbar,
.task-panel,
.metric-grid {
  margin-bottom: 16px;
}

.page-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
}

.page-header h1 {
  margin: 0 0 6px;
}

.page-header p {
  margin: 0;
  color: #64748b;
}

.metric-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: 12px;
}

.metric-grid > div,
.task-panel {
  border: 1px solid #dcdfe6;
  border-radius: 6px;
  background: #fff;
}

.metric-grid > div {
  padding: 14px;
}

.metric-grid span {
  display: block;
  color: #64748b;
  margin-bottom: 6px;
}

.metric-grid strong {
  color: #0f172a;
  font-size: 24px;
}

.toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.task-panel {
  padding: 16px;
}

@media (max-width: 760px) {
  .data-quality-workbench {
    padding: 16px;
  }

  .page-header {
    flex-direction: column;
  }
}
</style>
