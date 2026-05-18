<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">CRM 工作区</p>
        <h1>客户管理</h1>
      </div>
      <div class="page-actions">
        <el-input
          v-model="filters.keyword"
          class="search-input"
          clearable
          placeholder="搜索客户或联系人"
          prefix-icon="el-icon-search"
          @clear="searchCustomers"
          @keyup.enter.native="searchCustomers"
        />
        <el-button type="primary" icon="el-icon-search" @click="searchCustomers">搜索</el-button>
        <el-button :loading="exporting" @click="exportCustomers">导出客户</el-button>
      </div>
    </div>
    <el-table :data="customers" stripe v-loading="loading">
      <el-table-column prop="name" label="客户名称" />
      <el-table-column prop="contactName" label="联系人" />
      <el-table-column prop="owner" label="负责人" />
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
import { exportTenantCustomers, fetchTenantCustomersPage } from '../api/tenant'

export default {
  name: 'TenantCustomers',
  data() {
    return {
      customers: [],
      filters: {
        keyword: ''
      },
      pagination: {
        page: 1,
        pageSize: 10,
        total: 0
      },
      loading: false,
      exporting: false
    }
  },
  async created() {
    await this.loadCustomers()
  },
  methods: {
    // 加载当前租户客户分页列表，关键词由后端在当前租户范围内匹配客户名称和联系人。
    async loadCustomers() {
      this.loading = true
      try {
        const keyword = this.filters.keyword.trim()
        const response = await fetchTenantCustomersPage({
          keyword: keyword || undefined,
          page: this.pagination.page,
          pageSize: this.pagination.pageSize
        })
        const data = response.data.data
        this.customers = data.records
        this.pagination.total = data.total
        this.pagination.page = data.page
        this.pagination.pageSize = data.pageSize
      } finally {
        this.loading = false
      }
    },
    // 新搜索从第一页开始，避免沿用旧页码导致用户误以为空结果。
    async searchCustomers() {
      this.pagination.page = 1
      await this.loadCustomers()
    },
    // 导出当前租户客户列表，后端会按套餐权益开关决定是否允许导出。
    async exportCustomers() {
      this.exporting = true
      try {
        const response = await exportTenantCustomers()
        const data = response.data.data
        const blob = new Blob([`\uFEFF${data.content}`], { type: 'text/csv;charset=utf-8;' })
        const url = window.URL.createObjectURL(blob)
        const link = document.createElement('a')
        link.href = url
        link.download = data.filename
        link.click()
        window.URL.revokeObjectURL(url)
        this.$message.success(`已导出 ${data.count} 条客户`)
      } finally {
        this.exporting = false
      }
    },
    // 切换页码时重新读取当前租户范围内的客户数据。
    async handlePageChange(page) {
      this.pagination.page = page
      await this.loadCustomers()
    },
    // 切换每页数量时回到第一页，避免当前页超出新的分页范围。
    async handlePageSizeChange(pageSize) {
      this.pagination.pageSize = pageSize
      this.pagination.page = 1
      await this.loadCustomers()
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
