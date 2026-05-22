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
    </div>

    <el-table :data="members" v-loading="loading" stripe>
      <el-table-column prop="name" label="姓名" min-width="140" />
      <el-table-column prop="email" label="邮箱" min-width="220" />
      <el-table-column prop="roleCode" label="角色" width="120" />
      <el-table-column prop="status" label="状态" width="120" />
      <el-table-column label="操作" width="180">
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
            v-if="canUseTenantButton('member.role')"
            type="text"
            size="small"
            :disabled="rowActionLoading !== ''"
            @click="openRoleDialog(row)"
          >
            调整角色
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

    <el-dialog title="调整角色" :visible.sync="roleDialog.visible" width="380px">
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
  </section>
</template>

<script>
import {
  fetchTenantMembers,
  inviteTenantMember,
  updateTenantMemberRole,
  updateTenantMemberStatus
} from '../api/tenant'
import buttonPermissionHelper from '../utils/buttonPermissions'

export default {
  name: 'TenantMembers',
  data() {
    return {
      members: [],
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
      }
    }
  },
  async created() {
    await this.loadMembers()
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
      const nextStatus = row.status === 'active' ? 'disabled' : 'active'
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
</style>
