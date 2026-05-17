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
          @clear="loadLeads"
          @keyup.enter.native="loadLeads"
        />
        <el-button type="primary" icon="el-icon-search" @click="loadLeads">搜索</el-button>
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
  </section>
</template>

<script>
import { fetchTenantLeads } from '../api/tenant'

export default {
  name: 'TenantLeads',
  data() {
    return {
      leads: [],
      filters: {
        keyword: ''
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
        const response = await fetchTenantLeads(keyword ? { keyword } : {})
        this.leads = response.data.data
      } finally {
        this.loading = false
      }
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

@media (max-width: 720px) {
  .page-actions {
    width: 100%;
    flex-wrap: wrap;
  }

  .search-input {
    width: 100%;
  }
}
</style>
