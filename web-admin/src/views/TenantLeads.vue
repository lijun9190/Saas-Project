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
        <el-button type="primary">新增线索</el-button>
      </div>
    </div>
    <el-table :data="leads" stripe v-loading="loading">
      <el-table-column prop="name" label="线索名称" />
      <el-table-column prop="source" label="来源" />
      <el-table-column prop="owner" label="负责人" />
      <el-table-column prop="status" label="状态" />
      <el-table-column label="操作" width="160">
        <template>
          <el-button type="text">分配</el-button>
          <el-button type="text">转客户</el-button>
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
  </section>
</template>

<script>
import { fetchTenantLeadsPage, fetchTenantMembers } from '../api/tenant'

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
      loading: false
    }
  },
  async created() {
    await Promise.all([this.loadOwners(), this.loadLeads()])
  },
  methods: {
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
