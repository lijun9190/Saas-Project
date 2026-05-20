<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">平台管理后台</p>
        <h1>权限字典</h1>
      </div>
      <div class="head-actions">
        <el-button :disabled="loading || saving" @click="$router.push('/platform/rbac/roles')">返回角色权限</el-button>
        <el-button type="primary" :disabled="loading || saving" @click="openCreateDialog">新增权限</el-button>
        <el-button type="primary" :loading="loading" :disabled="saving" @click="loadPermissions">刷新</el-button>
      </div>
    </div>

    <el-alert
      v-if="loadError"
      :title="loadError"
      type="error"
      show-icon
      class="permission-alert"
    />

    <el-card shadow="never" class="permission-card">
      <el-table
        v-loading="loading"
        :data="permissions"
        stripe
        empty-text="暂无权限"
      >
        <el-table-column prop="permissionCode" label="权限编码" min-width="220" />
        <el-table-column prop="permissionName" label="权限名称" min-width="160" />
        <el-table-column prop="permissionGroup" label="分组" min-width="140" />
        <el-table-column label="状态" width="100">
          <template slot-scope="{ row: permission }">
            <el-tag :type="permission.status === 'active' ? 'success' : 'info'" size="small">
              {{ permission.status === 'active' ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="150" fixed="right">
          <template slot-scope="{ row: permission }">
            <el-button type="text" size="mini" :disabled="saving" @click="openEditDialog(permission)">编辑</el-button>
            <el-button
              type="text"
              size="mini"
              :loading="statusChangingCode === permission.permissionCode"
              :disabled="saving || loading"
              @click="changePermissionStatus(permission)"
            >
              {{ permission.status === 'active' ? '停用' : '启用' }}
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog
      :title="formMode === 'create' ? '新增权限' : '编辑权限'"
      :visible.sync="dialogVisible"
      width="520px"
      :close-on-click-modal="false"
      @closed="resetPermissionForm"
    >
      <el-form ref="permissionFormRef" :model="permissionForm" :rules="permissionRules" label-width="96px">
        <el-form-item label="权限编码" prop="permissionCode">
          <el-input
            v-model.trim="permissionForm.permissionCode"
            :disabled="saving || formMode === 'edit'"
            maxlength="128"
            placeholder="如 platform.report.view"
          />
        </el-form-item>
        <el-form-item label="权限名称" prop="permissionName">
          <el-input v-model.trim="permissionForm.permissionName" :disabled="saving" maxlength="64" />
        </el-form-item>
        <el-form-item label="权限分组" prop="permissionGroup">
          <el-input v-model.trim="permissionForm.permissionGroup" :disabled="saving" maxlength="64" placeholder="如 platform" />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="permissionForm.status" :disabled="saving">
            <el-radio-button label="active">启用</el-radio-button>
            <el-radio-button label="inactive">停用</el-radio-button>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button :disabled="saving" @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitPermission">保存</el-button>
      </span>
    </el-dialog>
  </section>
</template>

<script>
import {
  createPlatformRbacPermission,
  fetchPlatformRbacPermissions,
  updatePlatformRbacPermission
} from '../api/platform'

// 创建权限字典表单默认值，避免新增和编辑弹窗之间残留旧权限信息。
function createDefaultPermissionForm() {
  return {
    permissionCode: '',
    permissionName: '',
    permissionGroup: '',
    status: 'active'
  }
}

export default {
  name: 'PlatformPermissions',
  data() {
    return {
      permissions: [],
      loading: false,
      saving: false,
      loadError: '',
      dialogVisible: false,
      formMode: 'create',
      statusChangingCode: '',
      permissionForm: createDefaultPermissionForm(),
      permissionRules: {
        permissionCode: [{ required: true, message: '请输入权限编码', trigger: 'blur' }],
        permissionName: [{ required: true, message: '请输入权限名称', trigger: 'blur' }],
        permissionGroup: [{ required: true, message: '请选择权限分组', trigger: 'blur' }],
        status: [{ required: true, message: '请选择权限状态', trigger: 'change' }]
      }
    }
  },
  async created() {
    await this.loadPermissions()
  },
  methods: {
    // 加载平台权限字典，权限编码、名称、分组和状态均以后端 RBAC 字典为准。
    async loadPermissions() {
      this.loading = true
      this.loadError = ''
      try {
        const response = await fetchPlatformRbacPermissions()
        this.permissions = response.data.data || []
      } catch (error) {
        this.permissions = []
        this.loadError = '权限字典加载失败，请稍后重试'
        this.$message.error(this.loadError)
      } finally {
        this.loading = false
      }
    },
    // 打开新增弹窗，要求平台运营填写稳定权限编码、名称和分组。
    openCreateDialog() {
      this.formMode = 'create'
      this.permissionForm = createDefaultPermissionForm()
      this.dialogVisible = true
      this.clearPermissionValidate()
    },
    // 打开编辑弹窗，复制当前行数据，避免未保存内容直接污染表格。
    openEditDialog(permission) {
      this.formMode = 'edit'
      this.permissionForm = {
        permissionCode: permission.permissionCode,
        permissionName: permission.permissionName,
        permissionGroup: permission.permissionGroup || permission.permissionDescription || '',
        status: permission.status || 'active'
      }
      this.dialogVisible = true
      this.clearPermissionValidate()
    },
    // 清理弹窗表单和校验状态，避免上一条权限的错误提示影响下一次维护。
    resetPermissionForm() {
      this.permissionForm = createDefaultPermissionForm()
      this.formMode = 'create'
      this.saving = false
      this.clearPermissionValidate()
    },
    // 延迟清理表单校验，确保 Element UI 表单已经挂载。
    clearPermissionValidate() {
      this.$nextTick(() => {
        if (this.$refs.permissionFormRef) {
          this.$refs.permissionFormRef.clearValidate()
        }
      })
    },
    // 提交新增或编辑，后端负责校验权限编码唯一性并写入平台审计日志。
    submitPermission() {
      this.$refs.permissionFormRef.validate(async valid => {
        if (!valid) {
          return
        }
        this.saving = true
        const payload = this.buildPermissionPayload(this.permissionForm.status)
        try {
          if (this.formMode === 'create') {
            await createPlatformRbacPermission(payload)
          } else {
            await updatePlatformRbacPermission(this.permissionForm.permissionCode, payload)
          }
          this.$message.success(this.formMode === 'create' ? '权限已新增' : '权限已保存')
          this.dialogVisible = false
          await this.loadPermissions()
        } catch (error) {
          this.$message.error('权限保存失败，请检查编码是否重复或稍后重试')
        } finally {
          this.saving = false
        }
      })
    },
    // 启停用权限时保留名称和分组，避免状态维护覆盖字典展示信息。
    async changePermissionStatus(permission) {
      const nextStatus = permission.status === 'active' ? 'inactive' : 'active'
      this.statusChangingCode = permission.permissionCode
      try {
        await updatePlatformRbacPermission(permission.permissionCode, {
          permissionName: permission.permissionName,
          permissionGroup: permission.permissionGroup || permission.permissionDescription || '',
          permissionDescription: permission.permissionGroup || permission.permissionDescription || '',
          status: nextStatus
        })
        this.$message.success(nextStatus === 'active' ? '权限已启用' : '权限已停用')
        await this.loadPermissions()
      } catch (error) {
        this.$message.error('权限状态更新失败，请稍后重试')
      } finally {
        this.statusChangingCode = ''
      }
    },
    // 兼容后端当前 permissionDescription 与 permissionGroup 等价的入参处理。
    buildPermissionPayload(status) {
      return {
        permissionCode: this.permissionForm.permissionCode,
        permissionName: this.permissionForm.permissionName,
        permissionGroup: this.permissionForm.permissionGroup,
        permissionDescription: this.permissionForm.permissionGroup,
        status
      }
    }
  }
}
</script>

<style scoped>
.head-actions {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.permission-alert {
  margin-bottom: 16px;
}

.permission-card {
  border: 1px solid #e5e7eb;
}
</style>
