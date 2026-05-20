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
          <el-button type="primary" icon="el-icon-plus" :disabled="loading || batchLoading" @click="openCreateDialog">
            新增平台账号
          </el-button>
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
        <el-table-column label="操作" width="180" fixed="right">
          <template slot-scope="{ row }">
            <el-button type="text" size="mini" @click="openResetDialog(row)">重置密码</el-button>
            <el-button type="text" size="mini" @click="openRoleDialog(row)">调整角色</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog
      title="新增平台账号"
      :visible.sync="createDialogVisible"
      width="440px"
      :close-on-click-modal="false"
      @closed="resetCreateForm"
    >
      <el-form ref="createForm" :model="createForm" :rules="createRules" label-width="96px">
        <el-form-item label="姓名" prop="name">
          <el-input v-model.trim="createForm.name" maxlength="64" placeholder="请输入姓名" />
        </el-form-item>
        <el-form-item label="邮箱" prop="email">
          <el-input v-model.trim="createForm.email" maxlength="128" placeholder="请输入登录邮箱" />
        </el-form-item>
        <el-form-item label="初始密码" prop="password">
          <el-input
            v-model="createForm.password"
            type="password"
            show-password
            maxlength="64"
            placeholder="至少 6 位"
          />
        </el-form-item>
        <el-form-item label="角色" prop="roleCode">
          <el-select v-model="createForm.roleCode" placeholder="请选择角色" class="dialog-select">
            <el-option label="平台运营" value="platform_operator" />
            <el-option label="平台管理员" value="platform_admin" />
          </el-select>
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button @click="createDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="createLoading" @click="submitCreateUser">创建</el-button>
      </span>
    </el-dialog>

    <el-dialog
      title="重置密码"
      :visible.sync="resetDialogVisible"
      width="420px"
      :close-on-click-modal="false"
      @closed="resetPasswordForm"
    >
      <el-form ref="resetForm" :model="resetForm" :rules="resetRules" label-width="96px">
        <el-form-item label="用户">
          <span>{{ resetTargetName }}</span>
        </el-form-item>
        <el-form-item label="新密码" prop="password">
          <el-input
            v-model="resetForm.password"
            type="password"
            show-password
            maxlength="64"
            placeholder="至少 6 位"
          />
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button @click="resetDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="resetLoading" @click="submitResetPassword">保存</el-button>
      </span>
    </el-dialog>

    <el-dialog
      title="调整角色"
      :visible.sync="roleDialogVisible"
      width="420px"
      :close-on-click-modal="false"
      @closed="resetRoleForm"
    >
      <el-form ref="roleForm" :model="roleForm" :rules="roleRules" label-width="96px">
        <el-form-item label="用户">
          <span>{{ roleTargetName }}</span>
        </el-form-item>
        <el-form-item label="角色" prop="roleCode">
          <el-select v-model="roleForm.roleCode" placeholder="请选择角色" class="dialog-select">
            <el-option label="平台运营" value="platform_operator" />
            <el-option label="平台管理员" value="platform_admin" />
          </el-select>
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button @click="roleDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="roleLoading" @click="submitRoleChange">保存</el-button>
      </span>
    </el-dialog>
  </section>
</template>

<script>
import {
  createPlatformUser,
  fetchPlatformUsers,
  resetPlatformUserPassword,
  updatePlatformUserRole,
  updatePlatformUsersStatus
} from '../api/platform'

// 生成平台用户筛选默认值，避免重置时保留旧查询条件。
function createDefaultFilters() {
  return {
    status: '',
    keyword: ''
  }
}

// 生成平台账号创建表单默认值，避免多次打开弹窗残留上一次录入结果。
function createDefaultCreateForm() {
  return {
    name: '',
    email: '',
    password: '',
    roleCode: 'platform_operator'
  }
}

// 生成平台用户重置密码表单默认值，确保弹窗关闭后不残留新密码。
function createDefaultResetForm() {
  return {
    userId: null,
    name: '',
    email: '',
    password: ''
  }
}

// 生成平台用户角色调整表单默认值，关闭弹窗后清理目标用户和角色选择。
function createDefaultRoleForm() {
  return {
    userId: null,
    name: '',
    email: '',
    roleCode: 'platform_operator'
  }
}

export default {
  name: 'PlatformUsers',
  data() {
    return {
      loading: false,
      createLoading: false,
      resetLoading: false,
      roleLoading: false,
      batchLoading: false,
      createDialogVisible: false,
      resetDialogVisible: false,
      roleDialogVisible: false,
      users: [],
      selectedRows: [],
      filters: createDefaultFilters(),
      createForm: createDefaultCreateForm(),
      resetForm: createDefaultResetForm(),
      roleForm: createDefaultRoleForm(),
      createRules: {
        name: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
        email: [
          { required: true, message: '请输入邮箱', trigger: 'blur' },
          { type: 'email', message: '邮箱格式不正确', trigger: 'blur' }
        ],
        password: [
          { required: true, message: '请输入初始密码', trigger: 'blur' },
          { min: 6, message: '密码长度不能少于 6 位', trigger: 'blur' }
        ],
        roleCode: [{ required: true, message: '请选择角色', trigger: 'change' }]
      },
      resetRules: {
        password: [
          { required: true, message: '请输入新密码', trigger: 'blur' },
          { min: 6, message: '密码长度不能少于 6 位', trigger: 'blur' }
        ]
      },
      roleRules: {
        roleCode: [{ required: true, message: '请选择角色', trigger: 'change' }]
      }
    }
  },
  computed: {
    // 未选中平台用户时禁用批量操作，避免发送空列表请求。
    batchDisabled() {
      return this.selectedRows.length === 0 || this.loading || this.batchLoading
    },
    // 展示当前重置目标，避免运营在弹窗内误判账号。
    resetTargetName() {
      if (!this.resetForm.userId) {
        return '-'
      }
      return `${this.resetForm.name}（${this.resetForm.email}）`
    },
    // 展示当前角色调整目标，避免运营误改其他平台账号。
    roleTargetName() {
      if (!this.roleForm.userId) {
        return '-'
      }
      return `${this.roleForm.name}（${this.roleForm.email}）`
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
    // 打开创建平台账号弹窗，并重置上一次提交后的校验状态。
    openCreateDialog() {
      this.createDialogVisible = true
      this.$nextTick(() => {
        if (this.$refs.createForm) {
          this.$refs.createForm.clearValidate()
        }
      })
    },
    // 关闭弹窗后重置表单，避免初始密码残留在页面内存中。
    resetCreateForm() {
      this.createForm = createDefaultCreateForm()
      if (this.$refs.createForm) {
        this.$refs.createForm.resetFields()
      }
    },
    // 创建平台运营账号，成功后刷新用户列表并关闭弹窗。
    submitCreateUser() {
      this.$refs.createForm.validate(async valid => {
        if (!valid) {
          return
        }
        this.createLoading = true
        try {
          await createPlatformUser(this.createForm)
          this.$message.success('已创建平台账号')
          this.createDialogVisible = false
          await this.loadUsers()
        } finally {
          this.createLoading = false
        }
      })
    },
    // 打开重置密码弹窗，只保留目标用户基础信息，新密码由运营重新输入。
    openResetDialog(row) {
      this.resetForm = {
        userId: row.userId,
        name: row.name,
        email: row.email,
        password: ''
      }
      this.resetDialogVisible = true
      this.$nextTick(() => {
        if (this.$refs.resetForm) {
          this.$refs.resetForm.clearValidate()
        }
      })
    },
    // 关闭重置密码弹窗后清空新密码，避免敏感输入残留在页面状态中。
    resetPasswordForm() {
      this.resetForm = createDefaultResetForm()
      if (this.$refs.resetForm) {
        this.$refs.resetForm.resetFields()
      }
    },
    // 提交平台用户密码重置请求，后端负责写入 BCrypt 摘要和脱敏审计。
    submitResetPassword() {
      this.$refs.resetForm.validate(async valid => {
        if (!valid) {
          return
        }
        this.resetLoading = true
        try {
          await resetPlatformUserPassword(this.resetForm.userId, {
            password: this.resetForm.password
          })
          this.$message.success('已重置用户密码')
          this.resetDialogVisible = false
          await this.loadUsers()
        } finally {
          this.resetLoading = false
        }
      })
    },
    // 打开角色调整弹窗，使用当前行角色回填表单便于运营确认变更。
    openRoleDialog(row) {
      this.roleForm = {
        userId: row.userId,
        name: row.name,
        email: row.email,
        roleCode: row.roleCode || 'platform_operator'
      }
      this.roleDialogVisible = true
      this.$nextTick(() => {
        if (this.$refs.roleForm) {
          this.$refs.roleForm.clearValidate()
        }
      })
    },
    // 关闭角色调整弹窗后清理目标用户信息，避免下一次打开沿用旧账号。
    resetRoleForm() {
      this.roleForm = createDefaultRoleForm()
      if (this.$refs.roleForm) {
        this.$refs.roleForm.resetFields()
      }
    },
    // 提交平台用户角色调整，成功后刷新列表以展示服务端最新角色。
    submitRoleChange() {
      this.$refs.roleForm.validate(async valid => {
        if (!valid) {
          return
        }
        this.roleLoading = true
        try {
          await updatePlatformUserRole(this.roleForm.userId, {
            roleCode: this.roleForm.roleCode
          })
          this.$message.success('已调整用户角色')
          this.roleDialogVisible = false
          await this.loadUsers()
        } finally {
          this.roleLoading = false
        }
      })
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

.dialog-select {
  width: 100%;
}
</style>
