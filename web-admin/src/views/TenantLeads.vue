<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">CRM 工作区</p>
        <h1>线索管理</h1>
      </div>
      <div class="page-actions">
        <el-input
          v-model="filters.keyword"
          class="search-input"
          clearable
          placeholder="搜索线索或来源"
          prefix-icon="el-icon-search"
          @clear="searchLeads"
          @keyup.enter.native="searchLeads"
        />
        <el-select
          v-model="filters.status"
          class="status-select"
          clearable
          placeholder="线索状态"
          @change="searchLeads"
          @clear="searchLeads"
        >
          <el-option label="新线索" value="new" />
          <el-option label="跟进中" value="following" />
          <el-option label="已转化" value="converted" />
        </el-select>
        <el-select
          v-model="filters.source"
          class="source-select"
          clearable
          placeholder="线索来源"
          @change="searchLeads"
          @clear="searchLeads"
        >
          <el-option label="官网表单" value="官网表单" />
          <el-option label="展会" value="展会" />
          <el-option label="手动录入" value="手动录入" />
          <el-option label="活动" value="活动" />
        </el-select>
        <el-select
          v-model="filters.ownerUserId"
          class="owner-select"
          clearable
          placeholder="负责人"
          @change="searchLeads"
          @clear="searchLeads"
        >
          <el-option
            v-for="member in owners"
            :key="member.userId"
            :label="member.name"
            :value="member.userId"
          />
        </el-select>
        <el-button type="primary" icon="el-icon-search" @click="searchLeads">搜索</el-button>
        <el-button v-if="canUseTenantButton('crm.customer.export')" :loading="exporting" @click="exportLeads">导出线索</el-button>
        <el-button v-if="canUseTenantButton('crm.lead.create')" type="primary">新增线索</el-button>
      </div>
    </div>
    <el-table :data="leads" stripe v-loading="loading">
      <el-table-column prop="name" label="线索名称" />
      <el-table-column prop="source" label="来源" />
      <el-table-column prop="owner" label="负责人" />
      <el-table-column prop="status" label="状态" />
      <el-table-column label="操作" width="200">
        <template slot-scope="scope">
          <el-button type="text" @click="openFollowDialog(scope.row)">跟进</el-button>
          <el-button v-if="canUseTenantButton('crm.lead.assign')" type="text">分配</el-button>
          <el-button v-if="canUseTenantButton('crm.lead.convert')" type="text">转客户</el-button>
        </template>
      </el-table-column>
    </el-table>
    <el-pagination
      class="pagination"
      background
      layout="total, prev, pager, next, sizes"
      :current-page="pagination.page"
      :page-size="pagination.pageSize"
      :page-sizes="[10, 20, 50, 100]"
      :total="pagination.total"
      @current-change="handlePageChange"
      @size-change="handlePageSizeChange"
    />
    <el-dialog
      :visible.sync="followDialog.visible"
      :title="followDialog.lead ? `跟进记录：${followDialog.lead.name}` : '跟进记录'"
      width="90%"
      custom-class="follow-dialog"
    >
      <div v-loading="followDialog.loading">
        <div v-if="followDialog.records.length" class="follow-list">
          <div v-for="record in followDialog.records" :key="record.id" class="follow-record">
            <div class="follow-record__meta">
              <span>{{ followTypeLabel(record.followType) }}</span>
              <span>{{ record.followedAt || '-' }}</span>
            </div>
            <p>{{ record.content }}</p>
          </div>
        </div>
        <el-empty v-else description="暂无跟进记录" />
        <el-form label-position="top" class="follow-form">
          <el-form-item label="跟进方式">
            <el-select v-model="followDialog.form.followType" class="follow-type-select">
              <el-option label="备注" value="note" />
              <el-option label="电话" value="phone" />
              <el-option label="微信" value="wechat" />
              <el-option label="面谈" value="meeting" />
            </el-select>
          </el-form-item>
          <el-form-item label="跟进内容">
            <el-input
              v-model="followDialog.form.content"
              type="textarea"
              :rows="4"
              maxlength="1000"
              show-word-limit
              placeholder="记录本次沟通要点、客户意向和下一步动作"
            />
          </el-form-item>
        </el-form>
      </div>
      <span slot="footer">
        <el-button @click="followDialog.visible = false">关闭</el-button>
        <el-button type="primary" :loading="followDialog.submitting" @click="submitFollowRecord">保存跟进</el-button>
      </span>
    </el-dialog>
  </section>
</template>

<script>
import {
  createTenantLeadFollowRecord,
  exportTenantLeads,
  fetchTenantLeadFollowRecords,
  fetchTenantLeadsPage,
  fetchTenantMembers
} from '../api/tenant'
import buttonPermissionHelper from '../utils/buttonPermissions'

export default {
  name: 'TenantLeads',
  data() {
    return {
      leads: [],
      owners: [],
      filters: {
        keyword: '',
        status: '',
        source: '',
        ownerUserId: ''
      },
      pagination: {
        page: 1,
        pageSize: 10,
        total: 0
      },
      followDialog: {
        visible: false,
        loading: false,
        submitting: false,
        lead: null,
        records: [],
        form: {
          followType: 'note',
          content: ''
        }
      },
      exporting: false,
      loading: false
    }
  },
  async created() {
    await Promise.all([this.loadOwners(), this.loadLeads()])
  },
  methods: {
    // 按服务端按钮权限摘要控制线索页操作入口，摘要未加载时保留入口以避免首屏闪烁。
    canUseTenantButton(buttonCode) {
      return buttonPermissionHelper.canUseButton(
        this.$store.state.tenantButtonPermissions,
        buttonCode,
        this.$store.state.tenantPermissions
      )
    },
    // 加载当前租户成员作为负责人筛选项，失败时保留空列表避免阻塞线索分页。
    async loadOwners() {
      try {
        const response = await fetchTenantMembers()
        this.owners = (response.data.data || []).filter(member => member.userId)
      } catch (error) {
        this.owners = []
      }
    },
    // 加载当前用户可见线索，关键词、状态、来源和负责人由后端在当前租户范围内组合筛选。
    async loadLeads() {
      this.loading = true
      try {
        const keyword = this.filters.keyword.trim()
        const response = await fetchTenantLeadsPage({
          keyword: keyword || undefined,
          status: this.filters.status || undefined,
          source: this.filters.source || undefined,
          ownerUserId: this.filters.ownerUserId || undefined,
          page: this.pagination.page,
          pageSize: this.pagination.pageSize
        })
        const data = response.data.data
        this.leads = data.records
        this.pagination.total = data.total
        this.pagination.page = data.page
        this.pagination.pageSize = data.pageSize
      } finally {
        this.loading = false
      }
    },
    // 新搜索从第一页开始，避免沿用旧页码导致用户误以为空结果。
    async searchLeads() {
      this.pagination.page = 1
      await this.loadLeads()
    },
    // 导出当前租户线索列表，后端会按登录态租户和套餐权益决定导出范围。
    async exportLeads() {
      this.exporting = true
      try {
        const response = await exportTenantLeads()
        const data = response.data.data
        const blob = new Blob([`\uFEFF${data.content}`], { type: 'text/csv;charset=utf-8;' })
        const url = window.URL.createObjectURL(blob)
        const link = document.createElement('a')
        link.href = url
        link.download = data.filename
        link.click()
        window.URL.revokeObjectURL(url)
        this.$message.success(`已导出 ${data.count} 条线索`)
      } finally {
        this.exporting = false
      }
    },
    // 切换页码时重新读取当前租户范围内的线索数据。
    async handlePageChange(page) {
      this.pagination.page = page
      await this.loadLeads()
    },
    // 切换每页数量时回到第一页，避免当前页超出新的分页范围。
    async handlePageSizeChange(pageSize) {
      this.pagination.pageSize = pageSize
      this.pagination.page = 1
      await this.loadLeads()
    },
    // 打开线索跟进弹窗时实时读取当前线索记录，避免列表页携带过多历史数据。
    async openFollowDialog(lead) {
      this.followDialog.visible = true
      this.followDialog.lead = lead
      this.followDialog.records = []
      this.followDialog.form = {
        followType: 'note',
        content: ''
      }
      await this.loadFollowRecords()
    },
    // 读取跟进记录时只传线索编号，租户边界由后端登录态和线索归属共同校验。
    async loadFollowRecords() {
      if (!this.followDialog.lead) {
        return
      }
      this.followDialog.loading = true
      try {
        const response = await fetchTenantLeadFollowRecords(this.followDialog.lead.id)
        this.followDialog.records = response.data.data || []
      } finally {
        this.followDialog.loading = false
      }
    },
    // 保存跟进记录时只提交业务内容，租户、线索和操作者不信任前端传值。
    async submitFollowRecord() {
      const content = this.followDialog.form.content.trim()
      if (!content) {
        this.$message.warning('请输入跟进内容')
        return
      }
      this.followDialog.submitting = true
      try {
        await createTenantLeadFollowRecord(this.followDialog.lead.id, {
          followType: this.followDialog.form.followType,
          content
        })
        this.$message.success('跟进记录已保存')
        this.followDialog.form.content = ''
        await this.loadFollowRecords()
      } finally {
        this.followDialog.submitting = false
      }
    },
    followTypeLabel(type) {
      const labels = {
        note: '备注',
        phone: '电话',
        wechat: '微信',
        meeting: '面谈'
      }
      return labels[type] || type
    }
  }
}
</script>

<style scoped>
.page-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.search-input {
  width: 240px;
}

.status-select,
.source-select,
.owner-select {
  width: 140px;
}

.pagination {
  margin-top: 16px;
  text-align: right;
}

.follow-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-bottom: 16px;
  max-height: 240px;
  overflow-y: auto;
}

.follow-record {
  border-bottom: 1px solid #ebeef5;
  padding-bottom: 10px;
}

.follow-record__meta {
  display: flex;
  justify-content: space-between;
  color: #909399;
  font-size: 12px;
  margin-bottom: 6px;
}

.follow-record p {
  color: #303133;
  line-height: 1.6;
  margin: 0;
  white-space: pre-wrap;
}

.follow-form {
  margin-top: 8px;
}

.follow-type-select {
  width: 160px;
}

::v-deep .follow-dialog {
  max-width: 560px;
}

@media (max-width: 720px) {
  .page-actions {
    width: 100%;
    flex-wrap: wrap;
  }

  .search-input {
    width: 100%;
  }

  .status-select,
  .source-select,
  .owner-select {
    width: 100%;
  }

  .pagination {
    text-align: left;
  }
}
</style>
