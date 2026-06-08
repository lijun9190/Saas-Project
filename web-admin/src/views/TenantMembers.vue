<template>
  <section>
    <div class="page-head">
      <div>
        <p class="eyebrow">租户后台</p>
        <h1>成员管理</h1>
      </div>
      <el-button
        v-if="canUseTenantButton('member.invite')"
        type="primary"
        @click="openInviteDialog"
      >
        邀请成员
      </el-button>
      <el-button
        v-if="canUseTenantButton('member.manage')"
        plain
        @click="departmentDialog.visible = true"
      >
        新增部门
      </el-button>
    </div>

    <el-table :data="members" v-loading="loading" stripe>
      <el-table-column prop="name" label="姓名" min-width="140" />
      <el-table-column prop="email" label="邮箱" min-width="220" />
      <el-table-column label="角色" width="120">
        <template slot-scope="{ row }">{{ roleName(row.roleCode) }}</template>
      </el-table-column>
      <el-table-column label="部门" width="140">
        <template slot-scope="{ row }">{{ departmentName(row.departmentId) }}</template>
      </el-table-column>
      <el-table-column prop="status" label="状态" width="120" />
      <el-table-column label="操作" width="250">
        <template slot-scope="{ row }">
          <el-button
            v-if="canUseTenantButton('member.status')"
            type="text"
            size="small"
            :loading="rowActionLoading === `status-${row.id}`"
            @click="toggleMemberStatus(row)"
          >
            {{ row.status === 'active' ? '停用' : '启用' }}
          </el-button>
          <el-button
            v-if="canUseTenantButton('member.status') && row.status === 'active'"
            type="text"
            size="small"
            @click="previewMemberHandover(row)"
          >
            停用前交接预检
          </el-button>
          <el-button
            v-if="canUseTenantButton('member.role')"
            type="text"
            size="small"
            :disabled="rowActionLoading !== ''"
            @click="openRoleDialog(row)"
          >
            调整角色
          </el-button>
          <el-button
            v-if="canUseTenantButton('member.manage')"
            type="text"
            size="small"
            @click="openMemberDepartmentDialog(row)"
          >
            调整部门
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog title="邀请成员" :visible.sync="inviteDialog.visible" width="420px">
      <el-alert
        class="member-dialog-alert"
        title="当前邀请会把已有登录账号加入本企业；如果账号不存在，请先完成注册。"
        type="info"
        :closable="false"
        show-icon
      />
      <el-form :model="inviteDialog.form" label-position="top">
        <el-form-item label="成员邮箱" required>
          <el-input
            v-model.trim="inviteDialog.form.email"
            placeholder="member@example.com"
            :disabled="inviteDialog.loading"
          />
        </el-form-item>
        <el-form-item label="角色" required>
          <el-select
            v-model="inviteDialog.form.roleCode"
            :disabled="inviteDialog.loading"
            class="member-role-select"
          >
            <el-option label="管理员" value="admin" />
            <el-option label="普通成员" value="member" />
          </el-select>
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button :disabled="inviteDialog.loading" @click="inviteDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="inviteDialog.loading" @click="submitInvite">确认邀请</el-button>
      </span>
    </el-dialog>

    <el-dialog title="新增部门" :visible.sync="departmentDialog.visible" width="420px">
      <el-form :model="departmentDialog.form" label-position="top">
        <el-form-item label="部门名称" required>
          <el-input v-model.trim="departmentDialog.form.departmentName" />
        </el-form-item>
        <el-form-item label="上级部门">
          <el-select v-model="departmentDialog.form.parentId" clearable class="member-role-select">
            <el-option
              v-for="department in departments"
              :key="department.id"
              :label="department.departmentName"
              :value="department.id"
            />
          </el-select>
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button :disabled="departmentDialog.loading" @click="departmentDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="departmentDialog.loading" @click="submitDepartment">保存</el-button>
      </span>
    </el-dialog>

    <el-dialog title="调整部门" :visible.sync="memberDepartmentDialog.visible" width="420px">
      <el-form :model="memberDepartmentDialog.form" label-position="top">
        <el-form-item label="成员">
          <el-input :value="memberDepartmentDialog.member ? memberDepartmentDialog.member.email : ''" disabled />
        </el-form-item>
        <el-form-item label="部门">
          <el-select v-model="memberDepartmentDialog.form.departmentId" clearable class="member-role-select">
            <el-option
              v-for="department in departments"
              :key="department.id"
              :label="department.departmentName"
              :value="department.id"
            />
          </el-select>
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button :disabled="memberDepartmentDialog.loading" @click="memberDepartmentDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="memberDepartmentDialog.loading" @click="submitMemberDepartment">保存</el-button>
      </span>
    </el-dialog>

    <el-dialog title="调整角色" :visible.sync="roleDialog.visible" width="380px" :modal="false">
      <el-form :model="roleDialog.form" label-position="top">
        <el-form-item label="成员">
          <el-input :value="roleDialog.member ? roleDialog.member.email : ''" disabled />
        </el-form-item>
        <el-form-item label="角色" required>
          <el-select
            v-model="roleDialog.form.roleCode"
            :disabled="roleDialog.loading"
            class="member-role-select"
          >
            <el-option label="企业所有者" value="owner" />
            <el-option label="管理员" value="admin" />
            <el-option label="普通成员" value="member" />
          </el-select>
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button :disabled="roleDialog.loading" @click="roleDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="roleDialog.loading" @click="submitRoleChange">保存</el-button>
      </span>
    </el-dialog>

    <el-dialog title="停用前交接预检" :visible.sync="handoverPreview.visible" width="420px">
      <div v-loading="handoverPreview.loading" class="handover-preview">
        <p>线索：{{ handoverPreview.data.leadCount || 0 }}</p>
        <p>客户：{{ handoverPreview.data.customerCount || 0 }}</p>
        <p>商机：{{ handoverPreview.data.opportunityCount || 0 }}</p>
        <p>任务：{{ handoverPreview.data.taskCount || 0 }}</p>
      </div>
      <span slot="footer">
        <el-button @click="handoverPreview.visible = false">关闭</el-button>
      </span>
    </el-dialog>
  </section>
</template>

<script>
import {
  assignTenantMemberDepartment,
  createTenantDepartment,
  fetchTenantDepartments,
  fetchTenantMembers,
  inviteTenantMember,
  previewMemberHandover as previewTenantMemberHandover,
  updateTenantMemberRole,
  updateTenantMemberStatus
} from '../api/tenant'
import buttonPermissionHelper from '../utils/buttonPermissions'

export default {
  name: 'TenantMembers',
  data() {
    return {
      members: [],
      departments: [],
      loading: false,
      rowActionLoading: '',
      inviteDialog: {
        visible: false,
        loading: false,
        form: {
          email: '',
          roleCode: 'member'
        }
      },
      roleDialog: {
        visible: false,
        loading: false,
        member: null,
        form: {
          roleCode: 'member'
        }
      },
      departmentDialog: {
        visible: false,
        loading: false,
        form: {
          departmentName: '',
          parentId: null
        }
      },
      memberDepartmentDialog: {
        visible: false,
        loading: false,
        member: null,
        form: {
          departmentId: null
        }
      },
      handoverPreview: {
        visible: false,
        loading: false,
        data: {}
      }
    }
  },
  async created() {
    await Promise.all([this.loadMembers(), this.loadDepartments()])
  },
  methods: {
    // 按服务端按钮权限摘要控制成员操作入口，真正的成员变更仍由后端 RBAC 拦截。
    canUseTenantButton(buttonCode) {
      return buttonPermissionHelper.canUseButton(
        this.$store.state.tenantButtonPermissions,
        buttonCode,
        this.$store.state.tenantPermissions
      )
    },
    // 加载当前租户成员，成员数据必须来自当前 tenant_id 边界。
    async loadMembers() {
      this.loading = true
      try {
        const response = await fetchTenantMembers()
        this.members = response.data.data
      } catch (error) {
        this.$message.error(this.errorMessage(error, '成员列表加载失败'))
      } finally {
        this.loading = false
      }
    },
    // 加载当前租户部门列表，成员归属展示和调整都使用这份租户内选项。
    async loadDepartments() {
      try {
        const response = await fetchTenantDepartments()
        this.departments = response.data.data || []
      } catch (error) {
        this.departments = []
        this.$message.error(this.errorMessage(error, '部门列表加载失败'))
      }
    },
    // 按部门编号展示部门名称，未归属部门的成员显示未分配。
    departmentName(departmentId) {
      const department = this.departments.find(item => item.id === departmentId)
      return department ? department.departmentName : '未分配'
    },
    // 将后端角色编码转换为业务可读中文，未知角色保留原编码便于排查配置问题。
    roleName(roleCode) {
      const roleNames = {
        owner: '企业所有者',
        admin: '管理员',
        member: '普通成员'
      }
      return roleNames[roleCode] || roleCode || '-'
    },
    // 打开邀请弹窗时重置表单，避免上一次输入影响下一次邀请。
    openInviteDialog() {
      this.inviteDialog.form = {
        email: '',
        roleCode: 'member'
      }
      this.inviteDialog.visible = true
    },
    // 提交成员邀请，后端负责校验账号是否存在、套餐容量和重复加入。
    async submitInvite() {
      if (!this.inviteDialog.form.email) {
        this.$message.error('请填写成员邮箱')
        return
      }
      this.inviteDialog.loading = true
      try {
        await inviteTenantMember(this.inviteDialog.form)
        this.$message.success('成员邀请成功')
        this.inviteDialog.visible = false
        await this.loadMembers()
      } catch (error) {
        this.$message.error(this.errorMessage(error, '成员邀请失败'))
      } finally {
        this.inviteDialog.loading = false
      }
    },
    // 启停成员只提交目标状态，成员归属和权限由后端根据当前租户校验。
    async toggleMemberStatus(row) {
      const nextStatus = row.status === 'active' ? 'inactive' : 'active'
      this.rowActionLoading = `status-${row.id}`
      try {
        await updateTenantMemberStatus(row.id, { status: nextStatus })
        this.$message.success(nextStatus === 'active' ? '成员已启用' : '成员已停用')
        await this.loadMembers()
      } catch (error) {
        this.$message.error(this.errorMessage(error, '成员状态更新失败'))
      } finally {
        this.rowActionLoading = ''
      }
    },
    // 停用成员前预检其名下 CRM 数据，提醒管理员先完成交接。
    async previewMemberHandover(row) {
      this.handoverPreview.loading = true
      try {
        const response = await previewTenantMemberHandover(row.memberId || row.id)
        this.handoverPreview.data = response.data.data || {}
        this.handoverPreview.visible = true
      } catch (error) {
        this.$message.error(this.errorMessage(error, '交接预检失败'))
      } finally {
        this.handoverPreview.loading = false
      }
    },
    // 打开角色调整弹窗时复制当前角色，避免直接修改表格行对象。
    openRoleDialog(row) {
      this.roleDialog.member = row
      this.roleDialog.form = {
        roleCode: row.roleCode || 'member'
      }
      this.roleDialog.visible = true
    },
    // 提交角色变更，后端会校验角色白名单并写入租户侧审计日志。
    async submitRoleChange() {
      if (!this.roleDialog.member) {
        return
      }
      this.roleDialog.loading = true
      try {
        await updateTenantMemberRole(this.roleDialog.member.id, this.roleDialog.form)
        this.$message.success('成员角色已更新')
        this.roleDialog.visible = false
        await this.loadMembers()
      } catch (error) {
        this.$message.error(this.errorMessage(error, '成员角色更新失败'))
      } finally {
        this.roleDialog.loading = false
      }
    },
    // 打开成员部门调整弹窗，复制当前部门避免直接修改表格行对象。
    openMemberDepartmentDialog(row) {
      this.memberDepartmentDialog.member = row
      this.memberDepartmentDialog.form = {
        departmentId: row.departmentId || null
      }
      this.memberDepartmentDialog.visible = true
    },
    // 新增部门后刷新部门选项，供后续成员归属立即选择。
    async submitDepartment() {
      if (!this.departmentDialog.form.departmentName) {
        this.$message.error('请填写部门名称')
        return
      }
      this.departmentDialog.loading = true
      try {
        await createTenantDepartment(this.departmentDialog.form)
        this.$message.success('部门已新增')
        this.departmentDialog.visible = false
        this.departmentDialog.form = { departmentName: '', parentId: null }
        await this.loadDepartments()
      } catch (error) {
        this.$message.error(this.errorMessage(error, '部门新增失败'))
      } finally {
        this.departmentDialog.loading = false
      }
    },
    // 保存成员部门归属后刷新成员列表，服务端负责校验成员和部门都属于当前租户。
    async submitMemberDepartment() {
      if (!this.memberDepartmentDialog.member) {
        return
      }
      this.memberDepartmentDialog.loading = true
      try {
        await assignTenantMemberDepartment(
          this.memberDepartmentDialog.member.memberId || this.memberDepartmentDialog.member.id,
          this.memberDepartmentDialog.form
        )
        this.$message.success('成员部门已更新')
        this.memberDepartmentDialog.visible = false
        await this.loadMembers()
      } catch (error) {
        this.$message.error(this.errorMessage(error, '成员部门更新失败'))
      } finally {
        this.memberDepartmentDialog.loading = false
      }
    },
    // 统一读取后端 ApiResponse 错误消息，避免吞掉容量、重复成员等业务提示。
    errorMessage(error, fallback) {
      return error && error.response && error.response.data && error.response.data.message
        ? error.response.data.message
        : fallback
    }
  }
}
</script>

<style scoped>
.member-dialog-alert {
  margin-bottom: 16px;
}

.member-role-select {
  width: 100%;
}

.handover-preview {
  color: #475569;
  line-height: 1.8;
}
</style>
