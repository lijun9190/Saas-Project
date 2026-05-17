<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">平台管理后台</p>
        <h1>用户管理</h1>
      </div>
    </div>

    <el-card shadow="never" class="users-card">
      <div class="toolbar">
        <div class="toolbar-filters">
          <el-select v-model="filters.status" clearable placeholder="账号状态" class="filter-item">
            <el-option label="启用" value="active" />
            <el-option label="停用" value="inactive" />
          </el-select>
          <el-input
            v-model.trim="filters.keyword"
            clearable
            placeholder="搜索姓名或邮箱"
            class="filter-item keyword-item"
            @keyup.enter.native="loadUsers"
          />
          <el-button type="primary" :loading="loading" @click="loadUsers">查询</el-button>
          <el-button @click="resetFilters">重置</el-button>
        </div>
        <div class="toolbar-actions">
          <el-button type="success" :disabled="batchDisabled" :loading="batchLoading" @click="submitBatchStatus('active')">
            批量启用
          </el-button>
          <el-button type="warning" :disabled="batchDisabled" :loading="batchLoading" @click="submitBatchStatus('inactive')">
            批量停用
          </el-button>
        </div>
      </div>

      <el-table
        v-loading="loading"
        :data="users"
        stripe
        @selection-change="handleSelectionChange"
      >
        <el-table-column type="selection" width="48" />
        <el-table-column prop="name" label="姓名" min-width="120" />
        <el-table-column prop="email" label="邮箱" min-width="220" />
        <el-table-column prop="userType" label="账号类型" width="120" />
        <el-table-column prop="roleCode" label="角色" width="140" />
        <el-table-column label="状态" width="120">
          <template slot-scope="{ row }">
            <el-tag :type="row.status === 'active' ? 'success' : 'info'" size="small">
              {{ row.status === 'active' ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </section>
</template>

<script>
import { fetchPlatformUsers, updatePlatformUsersStatus } from '../api/platform'

// 生成平台用户筛选默认值，避免重置时保留旧查询条件。
function createDefaultFilters() {
  return {
    status: '',
    keyword: ''
  }
}

export default {
  name: 'PlatformUsers',
  data() {
    return {
      loading: false,
      batchLoading: false,
      users: [],
      selectedRows: [],
      filters: createDefaultFilters()
    }
  },
  computed: {
    // 未选中平台用户时禁用批量操作，避免发送空列表请求。
    batchDisabled() {
      return this.selectedRows.length === 0 || this.loading || this.batchLoading
    }
  },
  async created() {
    await this.loadUsers()
  },
  methods: {
    // 按当前状态筛选和关键字搜索加载平台用户列表。
    async loadUsers() {
      this.loading = true
      try {
        const response = await fetchPlatformUsers({
          status: this.filters.status || undefined,
          keyword: this.filters.keyword || undefined
        })
        this.users = response.data.data
        this.selectedRows = []
      } finally {
        this.loading = false
      }
    },
    // 重置平台用户筛选条件并重新查询完整列表。
    async resetFilters() {
      this.filters = createDefaultFilters()
      await this.loadUsers()
    },
    // 保存当前表格勾选结果，用于批量启停用。
    handleSelectionChange(rows) {
      this.selectedRows = rows
    },
    // 批量更新平台用户状态，成功后刷新列表并清空选中项。
    async submitBatchStatus(status) {
      this.batchLoading = true
      try {
        await updatePlatformUsersStatus({
          userIds: this.selectedRows.map(item => item.userId),
          status
        })
        this.$message.success(status === 'active' ? '已批量启用用户' : '已批量停用用户')
        await this.loadUsers()
      } finally {
        this.batchLoading = false
      }
    }
  }
}
</script>

<style scoped>
.users-card {
  border: 1px solid #e5e7eb;
}

.toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
  margin-bottom: 20px;
  flex-wrap: wrap;
}

.toolbar-filters,
.toolbar-actions {
  display: flex;
  gap: 12px;
  align-items: center;
  flex-wrap: wrap;
}

.filter-item {
  width: 140px;
}

.keyword-item {
  width: 260px;
}
</style>
