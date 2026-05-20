<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">平台管理后台</p>
        <h1>角色权限</h1>
      </div>
      <div class="head-actions">
        <el-select v-model="roleScope" class="scope-select" :disabled="loading || saving" @change="loadRoles">
          <el-option label="平台角色" value="platform" />
          <el-option label="租户角色" value="tenant" />
        </el-select>
        <el-button type="primary" :disabled="loading || saving" @click="showCreateRoleDialog">新增角色</el-button>
        <el-button :disabled="loading || saving" @click="goPermissionDictionary">权限字典</el-button>
        <el-button type="primary" :loading="loading" :disabled="saving" @click="loadRoles">刷新</el-button>
      </div>
    </div>

    <el-alert
      v-if="loadError"
      :title="loadError"
      type="error"
      show-icon
      class="rbac-alert"
    />

    <div class="rbac-layout">
      <el-card shadow="never" class="role-list-card">
        <div slot="header" class="card-header">
          <span>角色列表</span>
        </div>
        <el-table
          v-loading="loading"
          :data="roles"
          highlight-current-row
          empty-text="暂无角色"
          @current-change="selectRole"
        >
          <el-table-column prop="roleName" label="角色" min-width="120" />
          <el-table-column prop="roleCode" label="编码" min-width="150" />
          <el-table-column label="状态" width="90">
            <template slot-scope="{ row: role }">
              <el-tag :type="role.status === 'active' ? 'success' : 'info'" size="small">
                {{ role.status === 'active' ? '启用' : '停用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="权限数" width="90">
            <template slot-scope="{ row }">
              {{ (row.permissionCodes || []).length }}
            </template>
          </el-table-column>
          <el-table-column label="操作" width="90">
            <template slot-scope="{ row: role }">
              <el-button
                type="text"
                size="mini"
                :loading="statusChangingKey === role.roleScope + ':' + role.roleCode"
                :disabled="saving || loading"
                @click.stop="changeRoleStatus(role)"
              >
                {{ role.status === 'active' ? '停用' : '启用' }}
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-card>

      <el-card shadow="never" class="permission-card">
        <div slot="header" class="card-header">
          <span>{{ selectedRole ? selectedRole.roleName : '权限集合' }}</span>
          <el-tag v-if="selectedRole" size="small">{{ selectedRole.roleCode }}</el-tag>
        </div>

        <el-empty v-if="!selectedRole && !loading" description="请选择一个角色" />

        <div v-else v-loading="loading" class="permission-editor">
          <el-checkbox-group v-model="selectedPermissionCodes">
            <div v-for="group in assignablePermissionGroups" :key="group.group" class="permission-group">
              <h3>{{ group.group }}</h3>
              <div class="permission-options">
                <el-checkbox
                  v-for="permission in group.permissions"
                  :key="permission.permissionCode"
                  :label="permission.permissionCode"
                  border
                >
                  <span class="permission-name">{{ permission.permissionName }}</span>
                  <small>{{ permission.permissionCode }}</small>
                  <el-tag size="mini" type="success">启用</el-tag>
                </el-checkbox>
              </div>
            </div>
          </el-checkbox-group>

          <div v-if="historicalPermissions.length" class="historical-permissions">
            <h3>历史未知/停用</h3>
            <el-tag
              v-for="permission in historicalPermissions"
              :key="permission.permissionCode"
              type="info"
              effect="plain"
              class="historical-tag"
            >
              {{ permission.permissionName }} / {{ permission.permissionCode }}
            </el-tag>
          </div>

          <div class="editor-footer">
            <span class="selection-summary">已选 {{ selectedPermissionCodes.length }} 项权限</span>
            <el-button
              type="primary"
              :loading="saving"
              :disabled="!selectedRole || selectedRole.status !== 'active' || loading"
              @click="saveRolePermissions"
            >
              保存授权
            </el-button>
          </div>
        </div>
      </el-card>
    </div>

    <el-dialog title="新增角色" :visible.sync="createDialogVisible" width="460px" @closed="resetCreateRoleForm">
      <el-form ref="createRoleFormRef" :model="createRoleForm" :rules="createRoleRules" label-width="90px">
        <el-form-item label="角色范围" prop="roleScope">
          <el-select v-model="createRoleForm.roleScope" class="dialog-select" :disabled="creatingRole">
            <el-option label="平台角色" value="platform" />
            <el-option label="租户角色" value="tenant" />
          </el-select>
        </el-form-item>
        <el-form-item label="角色编码" prop="roleCode">
          <el-input v-model.trim="createRoleForm.roleCode" :disabled="creatingRole" placeholder="如 platform_finance" />
        </el-form-item>
        <el-form-item label="角色名称" prop="roleName">
          <el-input v-model.trim="createRoleForm.roleName" :disabled="creatingRole" placeholder="如 财务运营" />
        </el-form-item>
      </el-form>
      <div slot="footer">
        <el-button :disabled="creatingRole" @click="createDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="creatingRole" @click="submitCreateRole">保存</el-button>
      </div>
    </el-dialog>

  </section>
</template>

<script>
import {
  createPlatformRbacRole,
  fetchPlatformRbacPermissions,
  fetchPlatformRbacRoles,
  updatePlatformRbacRoleStatus,
  updatePlatformRolePermissions
} from '../api/platform'

export default {
  name: 'PlatformRolePermissions',
  data() {
    return {
      roleScope: 'platform',
      roles: [],
      permissionOptions: [],
      selectedRole: null,
      selectedPermissionCodes: [],
      loading: false,
      saving: false,
      loadError: '',
      createDialogVisible: false,
      creatingRole: false,
      statusChangingKey: '',
      createRoleForm: {
        roleScope: 'platform',
        roleCode: '',
        roleName: ''
      },
      createRoleRules: {
        roleScope: [{ required: true, message: '请选择角色范围', trigger: 'change' }],
        roleCode: [{ required: true, message: '请输入角色编码', trigger: 'blur' }],
        roleName: [{ required: true, message: '请输入角色名称', trigger: 'blur' }]
      }
    }
  },
  computed: {
    // 合并服务端权限字典和角色返回的未知权限，避免历史授权关系中的新权限无法展示。
    allPermissions() {
      const byCode = new Map()
      this.permissionOptions.forEach(permission => {
        byCode.set(permission.permissionCode, permission)
      })
      this.roles.forEach(role => {
        const rolePermissions = role.permissions || []
        rolePermissions.forEach(permission => {
          if (!byCode.has(permission.permissionCode)) {
            byCode.set(permission.permissionCode, {
              permissionCode: permission.permissionCode,
              permissionName: permission.permissionName || permission.permissionCode,
              permissionGroup: permission.permissionGroup || '其他权限',
              permissionDescription: permission.permissionDescription || permission.permissionGroup || '其他权限',
              status: permission.status || 'inactive',
              assignable: permission.assignable === true,
              historical: permission.historical === true
            })
          }
        })
        ;(role.permissionCodes || []).forEach(permissionCode => {
          if (!byCode.has(permissionCode)) {
            byCode.set(permissionCode, {
              permissionCode,
              permissionName: '历史未知/停用项',
              permissionGroup: '历史权限',
              permissionDescription: '历史权限',
              status: 'inactive',
              assignable: false,
              historical: true
            })
          }
        })
      })
      return Array.from(byCode.values())
    },
    // 按业务分组展示权限，便于平台运营核对授权范围。
    permissionGroups() {
      const groups = new Map()
      this.allPermissions.forEach(permission => {
        const groupName = permission.permissionGroup || '其他权限'
        if (!groups.has(groupName)) {
          groups.set(groupName, [])
        }
        groups.get(groupName).push(permission)
      })
      return Array.from(groups.entries()).map(([group, permissions]) => ({
        group,
        permissions
      }))
    },
    // 授权勾选全集仅包含启用权限，停用权限只能在历史区和字典中查看维护。
    assignablePermissionGroups() {
      return this.permissionGroups
        .map(group => ({
          group: group.group,
          permissions: group.permissions.filter(permission => permission.assignable !== false && permission.status !== 'inactive')
        }))
        .filter(group => group.permissions.length > 0)
    },
    // 已存在角色关系中的停用或未知权限保留展示，避免运营误判为角色从未拥有该权限。
    historicalPermissions() {
      if (!this.selectedRole) {
        return []
      }
      const selected = new Set(this.selectedRole.permissionCodes || [])
      return this.allPermissions.filter(permission => selected.has(permission.permissionCode)
        && (permission.assignable === false || permission.status === 'inactive' || permission.historical === true))
    }
  },
  async created() {
    await this.loadRoles()
  },
  methods: {
    // 加载指定后台范围的角色权限摘要，角色和已授权权限均来自后端真实 RBAC 表。
    async loadRoles() {
      this.loading = true
      this.loadError = ''
      try {
        const [permissionResponse, roleResponse] = await Promise.all([
          fetchPlatformRbacPermissions(),
          fetchPlatformRbacRoles({ roleScope: this.roleScope })
        ])
        this.permissionOptions = permissionResponse.data.data || []
        this.roles = roleResponse.data.data || []
        this.selectRole(this.roles[0] || null)
      } catch (error) {
        this.roles = []
        this.permissionOptions = []
        this.selectRole(null)
        this.loadError = '角色权限加载失败，请稍后重试'
        this.$message.error(this.loadError)
      } finally {
        this.loading = false
      }
    },
    // 选择角色时复制权限编码，避免勾选中的临时状态直接修改列表数据。
    selectRole(role) {
      this.selectedRole = role
      const assignableCodes = new Set(this.permissionOptions
        .filter(permission => permission.assignable !== false && permission.status !== 'inactive')
        .map(permission => permission.permissionCode))
      this.selectedPermissionCodes = role && Array.isArray(role.permissionCodes)
        ? role.permissionCodes.filter(permissionCode => assignableCodes.has(permissionCode))
        : []
    },
    // 打开新增角色弹窗，默认沿用当前页面正在维护的角色范围。
    showCreateRoleDialog() {
      this.createRoleForm = {
        roleScope: this.roleScope,
        roleCode: '',
        roleName: ''
      }
      this.createDialogVisible = true
    },
    // 跳转到独立权限字典页面，角色授权页只保留授权相关主流程。
    goPermissionDictionary() {
      this.$router.push('/platform/rbac/permissions')
    },
    // 关闭弹窗后清理表单校验状态，避免上次错误影响下一次创建。
    resetCreateRoleForm() {
      if (this.$refs.createRoleFormRef) {
        this.$refs.createRoleFormRef.clearValidate()
      }
      this.creatingRole = false
    },
    // 新增角色后切换到该角色范围并刷新列表，确保状态来自服务端真实角色表。
    submitCreateRole() {
      this.$refs.createRoleFormRef.validate(async valid => {
        if (!valid) {
          return
        }
        this.creatingRole = true
        try {
          const response = await createPlatformRbacRole(this.createRoleForm)
          const createdRole = response.data.data
          this.createDialogVisible = false
          this.roleScope = createdRole.roleScope || this.createRoleForm.roleScope
          await this.loadRoles()
          const matchedRole = this.roles.find(role => role.roleScope === createdRole.roleScope && role.roleCode === createdRole.roleCode)
          this.selectRole(matchedRole || createdRole)
          this.$message.success('角色已创建')
        } catch (error) {
          this.$message.error('角色创建失败，请检查编码是否重复')
        } finally {
          this.creatingRole = false
        }
      })
    },
    // 启用或停用角色后刷新当前行状态，停用角色保留展示但不能继续保存授权。
    async changeRoleStatus(role) {
      if (!role) {
        return
      }
      const nextStatus = role.status === 'active' ? 'inactive' : 'active'
      this.statusChangingKey = role.roleScope + ':' + role.roleCode
      try {
        const response = await updatePlatformRbacRoleStatus(role.roleCode, {
          roleScope: role.roleScope || this.roleScope,
          status: nextStatus
        })
        const updatedRole = response.data.data
        this.roles = this.roles.map(item => (item.roleCode === updatedRole.roleCode && item.roleScope === updatedRole.roleScope)
          ? Object.assign({}, item, updatedRole)
          : item)
        if (this.selectedRole && this.selectedRole.roleCode === updatedRole.roleCode && this.selectedRole.roleScope === updatedRole.roleScope) {
          this.selectRole(Object.assign({}, this.selectedRole, updatedRole))
        }
        this.$message.success(nextStatus === 'active' ? '角色已启用' : '角色已停用')
      } catch (error) {
        this.$message.error('角色状态更新失败，请稍后重试')
      } finally {
        this.statusChangingKey = ''
      }
    },
    // 保存当前角色授权集合，提交后以后端返回结果刷新当前角色权限。
    async saveRolePermissions() {
      if (!this.selectedRole || this.selectedRole.status !== 'active') {
        return
      }
      this.saving = true
      try {
        const response = await updatePlatformRolePermissions(this.selectedRole.roleCode, {
          roleScope: this.selectedRole.roleScope || this.roleScope,
          permissionCodes: this.selectedPermissionCodes
        })
        const updatedRole = response.data.data
        this.roles = this.roles.map(role => (role.roleCode === updatedRole.roleCode && role.roleScope === updatedRole.roleScope)
          ? updatedRole
          : role)
        this.selectRole(updatedRole)
        this.$message.success('角色授权已保存')
      } catch (error) {
        this.$message.error('角色授权保存失败，请检查权限编码或稍后重试')
      } finally {
        this.saving = false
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
}

.scope-select {
  width: 140px;
}

.dialog-select {
  width: 100%;
}

.rbac-alert {
  margin-bottom: 16px;
}

.rbac-layout {
  display: grid;
  grid-template-columns: minmax(320px, 38%) minmax(0, 1fr);
  gap: 16px;
}

.role-list-card,
.permission-card {
  border: 1px solid #e5e7eb;
}

.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.permission-editor {
  min-height: 360px;
}

.permission-group + .permission-group {
  margin-top: 20px;
}

.permission-group h3 {
  margin: 0 0 12px;
  font-size: 15px;
  color: #111827;
}

.permission-options {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  gap: 10px;
}

.permission-options .el-checkbox {
  display: flex;
  align-items: center;
  height: auto;
  min-height: 56px;
  margin: 0;
  white-space: normal;
}

.permission-name {
  display: block;
  line-height: 20px;
}

.permission-options small {
  display: block;
  margin-top: 2px;
  color: #6b7280;
  line-height: 16px;
}

.historical-permissions {
  margin-top: 20px;
  padding-top: 16px;
  border-top: 1px dashed #d1d5db;
}

.historical-permissions h3 {
  margin: 0 0 10px;
  font-size: 14px;
  color: #4b5563;
}

.historical-tag {
  margin: 0 8px 8px 0;
}

.editor-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: 24px;
  padding-top: 16px;
  border-top: 1px solid #e5e7eb;
}

.selection-summary {
  color: #64748b;
  font-size: 13px;
}

@media (max-width: 1100px) {
  .rbac-layout {
    grid-template-columns: 1fr;
  }
}
</style>
