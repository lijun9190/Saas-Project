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
import { fetchTenantLeadsPage } from '../api/tenant'

export default {
  name: 'TenantLeads',
  data() {
    return {
      leads: [],
      filters: {
        keyword: ''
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
    await this.loadLeads()
  },
  methods: {
    // 加载当前用户可见线索，关键词由后端在当前租户范围内匹配线索名称和来源。
    async loadLeads() {
      this.loading = true
      try {
        const keyword = this.filters.keyword.trim()
        const response = await fetchTenantLeadsPage({
          keyword: keyword || undefined,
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

  .pagination {
    text-align: left;
  }
}
</style>
