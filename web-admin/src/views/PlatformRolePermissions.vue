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
          <el-table-column label="权限数" width="90">
            <template slot-scope="{ row }">
              {{ (row.permissionCodes || []).length }}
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
            <div v-for="group in permissionGroups" :key="group.group" class="permission-group">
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
                </el-checkbox>
              </div>
            </div>
          </el-checkbox-group>

          <div class="editor-footer">
            <span class="selection-summary">已选 {{ selectedPermissionCodes.length }} 项权限</span>
            <el-button
              type="primary"
              :loading="saving"
              :disabled="!selectedRole || loading"
              @click="saveRolePermissions"
            >
              保存授权
            </el-button>
          </div>
        </div>
      </el-card>
    </div>
  </section>
</template>

<script>
import { fetchPlatformRbacRoles, updatePlatformRolePermissions } from '../api/platform'

const DEFAULT_PERMISSION_OPTIONS = [
  { permissionCode: 'platform.tenant.manage', permissionName: '租户运营管理', permissionGroup: '平台运营' },
  { permissionCode: 'platform.user.manage', permissionName: '平台用户管理', permissionGroup: '平台运营' },
  { permissionCode: 'platform.order.manage', permissionName: '订单运营管理', permissionGroup: '平台运营' },
  { permissionCode: 'platform.plan.manage', permissionName: '套餐配置管理', permissionGroup: '平台运营' },
  { permissionCode: 'platform.audit.view', permissionName: '审计日志查看', permissionGroup: '平台运营' },
  { permissionCode: 'tenant.profile.manage', permissionName: '企业资料维护', permissionGroup: '租户管理' },
  { permissionCode: 'member.manage', permissionName: '成员管理', permissionGroup: '租户管理' },
  { permissionCode: 'crm.manage', permissionName: 'CRM 兼容管理', permissionGroup: 'CRM' },
  { permissionCode: 'crm.lead.manage', permissionName: '线索管理', permissionGroup: 'CRM' },
  { permissionCode: 'crm.customer.manage', permissionName: '客户管理', permissionGroup: 'CRM' },
  { permissionCode: 'crm.follow.manage', permissionName: '跟进记录管理', permissionGroup: 'CRM' },
  { permissionCode: 'crm.assignment.manage', permissionName: '线索分配管理', permissionGroup: 'CRM' },
  { permissionCode: 'billing.manage', permissionName: '套餐订阅管理', permissionGroup: '商业化' },
  { permissionCode: 'customer.export', permissionName: '客户导出', permissionGroup: '商业化' },
  { permissionCode: 'dashboard.view', permissionName: '经营看板查看', permissionGroup: '租户管理' }
]

export default {
  name: 'PlatformRolePermissions',
  data() {
    return {
      roleScope: 'platform',
      roles: [],
      selectedRole: null,
      selectedPermissionCodes: [],
      loading: false,
      saving: false,
      loadError: ''
    }
  },
  computed: {
    // 合并前端已知权限和后端返回权限，避免历史库中新增权限无法展示。
    allPermissions() {
      const byCode = new Map()
      DEFAULT_PERMISSION_OPTIONS.forEach(permission => {
        byCode.set(permission.permissionCode, permission)
      })
      this.roles.forEach(role => {
        const rolePermissions = role.permissions || []
        rolePermissions.forEach(permission => {
          if (!byCode.has(permission.permissionCode)) {
            byCode.set(permission.permissionCode, {
              permissionCode: permission.permissionCode,
              permissionName: permission.permissionName || permission.permissionCode,
              permissionGroup: permission.permissionGroup || '其他权限'
            })
          }
        })
        ;(role.permissionCodes || []).forEach(permissionCode => {
          if (!byCode.has(permissionCode)) {
            byCode.set(permissionCode, {
              permissionCode,
              permissionName: permissionCode,
              permissionGroup: '其他权限'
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
        const response = await fetchPlatformRbacRoles({ roleScope: this.roleScope })
        this.roles = response.data.data || []
        this.selectRole(this.roles[0] || null)
      } catch (error) {
        this.roles = []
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
      this.selectedPermissionCodes = role && Array.isArray(role.permissionCodes)
        ? role.permissionCodes.slice()
        : []
    },
    // 保存当前角色授权集合，提交后以后端返回结果刷新当前角色权限。
    async saveRolePermissions() {
      if (!this.selectedRole) {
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
